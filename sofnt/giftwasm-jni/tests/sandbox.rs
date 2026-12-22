use sofntgiftwasm::*;

fn load(wat: &str) -> Result<Sandbox, String> {
    Sandbox::new(&compile(wat.as_bytes(), KIND_WAT)?)
}
fn run(wat: &str) -> Result<Frame, String> {
    load(wat)?.frame(0, &[], &[], None)
}
fn fails(wat: &str, why: &str) {
    let e = run(wat).err().expect("must fail");
    assert!(e.contains(why), "{e}");
}

#[test]
fn draws_and_reads_inputs() {
    let mut s = load(r#"(module (import "gift" "color" (func $c (param i32) (result i32)))
      (import "gift" "tint" (func $t (param i32 i32)))
      (func (export "gift_frame") (param i32) (result i32) (call $t (i32.const 0) (call $c (i32.const 1))) (i32.const 10)))"#).unwrap();
    let f = s.frame(0, &[1, 0x11223344], &[], None).unwrap();
    assert_eq!(f.next_ms, 33);
    assert_eq!(f.commands, vec![2, 0, 0x11223344, 0, 0, 0, 0]);
}

#[test]
fn no_wasi_and_no_foreign_imports() {
    fails(r#"(module (import "wasi_snapshot_preview1" "fd_write" (func (param i32 i32 i32 i32) (result i32)))
      (func (export "gift_frame") (param i32) (result i32) i32.const 0))"#, "forbidden_import");
    fails(r#"(module (import "env" "open" (func)) (func (export "gift_frame") (param i32) (result i32) i32.const 0))"#, "forbidden_import");
}

#[test]
fn endless_loop_stops_and_stays_stopped() {
    let mut s = load(r#"(module (func (export "gift_frame") (param i32) (result i32) (loop $l (br $l)) i32.const 0))"#).unwrap();
    assert!(s.frame(0, &[], &[], None).err().unwrap().contains("trap"));
    assert_eq!(s.frame(1, &[], &[], None).err().unwrap(), "module_stopped");
}

#[test]
fn endless_loop_in_start_and_init() {
    fails(r#"(module (func $s (loop $l (br $l))) (start $s) (func (export "gift_frame") (param i32) (result i32) i32.const 0))"#, "link");
    fails(r#"(module (func (export "gift_init") (loop $l (br $l))) (func (export "gift_frame") (param i32) (result i32) i32.const 0))"#, "trap");
}

#[test]
fn memory_is_capped() {
    assert!(run(r#"(module (memory 100) (func (export "gift_frame") (param i32) (result i32) i32.const 0))"#).is_err());
    let f = run(r#"(module (memory 1) (func (export "gift_frame") (param i32) (result i32)
      (if (i32.ne (memory.grow (i32.const 64)) (i32.const -1)) (then unreachable)) i32.const 0))"#);
    assert!(f.is_ok());
}

#[test]
fn recursion_output_and_bad_values() {
    fails(r#"(module (func $r (param i32) (result i32) (call $r (local.get 0))) (export "gift_frame" (func $r)))"#, "trap");
    fails(r#"(module (import "gift" "particle" (func $p (param f32 f32 f32 i32)))
      (func (export "gift_frame") (param i32) (result i32)
      (loop $l (call $p (f32.const 1) (f32.const 1) (f32.const 1) (i32.const 1)) (br $l)) i32.const 0))"#, "too_many_commands");
    fails(r#"(module (import "gift" "set" (func $s (param i32 i32 f32)))
      (func (export "gift_frame") (param i32) (result i32) (call $s (i32.const 0) (i32.const 0) (f32.const nan)) i32.const 0))"#, "not_a_number");
    fails(r#"(module (import "gift" "set" (func $s (param i32 i32 f32)))
      (func (export "gift_frame") (param i32) (result i32) (call $s (i32.const 999) (i32.const 0) (f32.const 1)) i32.const 0))"#, "bad_element");
}

#[test]
fn broken_and_wast() {
    assert!(compile(b"(module (func", KIND_WAT).is_err());
    assert!(compile(b"\0asm\x02\0\0\0", KIND_WASM).is_err());
    assert!(compile("(".repeat(100_000).as_bytes(), KIND_WAT).is_err());
    let w = br#"(module (func (export "gift_frame") (param i32) (result i32) i32.const 0)) (assert_return (invoke "gift_frame" (i32.const 0)) (i32.const 0))"#;
    assert!(Sandbox::new(&compile(w, KIND_WAST).unwrap()).is_ok());
}

const EMPTY: &str = r#"(func (export "gift_frame") (param i32) (result i32) i32.const 0)"#;

fn refused(body: &str, why: &str) {
    let wat = format!("(module {body} {EMPTY})");
    // both at import of a zip (compile) and on any binary given to the sandbox directly
    let e = compile(wat.as_bytes(), KIND_WAT).err().unwrap_or_else(|| panic!("accepted: {body}"));
    assert!(e.contains(why), "{body}: {e}");
    let e = Sandbox::new(&wat::parse_str(&wat).unwrap()).err().unwrap_or_else(|| panic!("instantiated: {body}"));
    assert!(e.contains(why), "{body}: {e}");
}

#[test]
fn import_allowlist() {
    refused(r#"(import "gift" "open_file" (func))"#, "forbidden_import");
    refused(r#"(import "other" "color" (func (param i32) (result i32)))"#, "forbidden_import");
    refused(r#"(import "gift" "color" (func (param i64) (result i32)))"#, "bad_import_signature");
    refused(r#"(import "gift" "color" (global i32))"#, "bad_import_signature");
    refused(r#"(import "gift" "set" (memory 1))"#, "bad_import_signature");
    refused(r#"(import "gift" "time_ms" (func (result i32))) (import "gift" "time_ms" (func (result i32)))"#, "duplicate_import");
}

#[test]
fn extensions_are_off() {
    refused("(memory i64 1)", "invalid");
    refused("(memory 1) (memory 1)", "invalid");
    refused("(func (result i32 i32) i32.const 0 i32.const 0)", "invalid");
    refused("(memory 1) (func i32.const 0 i32.const 0 i32.const 1 memory.fill)", "invalid");
    refused("(func (result externref) ref.null extern)", "invalid");
    refused("(func return_call 0)", "invalid");
    refused("(func (result v128) v128.const i64x2 0 0)", "invalid");
}

#[test]
fn value_stack_is_capped() {
    // 40 levels are under the recursion limit of 64, but 1000 locals each do not fit in 64 KiB
    let locals = " i64".repeat(1000);
    let wat = format!(
        r#"(module (func $r (param i32) (local{locals}) (if (local.get 0) (then (call $r (i32.sub (local.get 0) (i32.const 1))))))
           (func (export "gift_frame") (param i32) (result i32) (call $r (i32.const 40)) i32.const 0))"#
    );
    let r = load(&wat).and_then(|mut s| s.frame(0, &[], &[], None));
    assert!(r.is_err(), "deep locals must not run");
}
