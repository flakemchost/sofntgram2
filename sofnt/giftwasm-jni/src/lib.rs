// SoFntGram Gift Sandbox (Gift API 1.0). Java: com.sofnt.messenger.gifts.wasm.GiftWasmNative
// A module gets NO WASI and no host access: only the functions of the "gift" import namespace below.
// Pure interpreter (wasmi): no JIT, instruction fuel, capped memory, capped output.
use wasmi::{Caller, Config, Engine, EnforcedLimits, Error, Linker, Module, Store, StoreLimits, StoreLimitsBuilder, TypedFunc};

pub const API_MAJOR: u32 = 1;
pub const MAX_SOURCE: usize = 256 * 1024;
pub const MAX_WASM: usize = 128 * 1024;
pub const MAX_MEMORY: usize = 2 * 1024 * 1024;
pub const MAX_COMMANDS: usize = 256;
pub const MAX_ELEMENTS: i32 = 64;
pub const SLOTS: usize = 16;
pub const RECORD: usize = 7;
const FUEL_INIT: u64 = 1_000_000;
const FUEL_CALL: u64 = 200_000;

pub const KIND_WASM: i32 = 0;
pub const KIND_WAT: i32 = 1;
pub const KIND_WAST: i32 = 2;

const OP_SET: i32 = 1;
const OP_TINT: i32 = 2;
const OP_PARTICLE: i32 = 3;
const OP_RECT: i32 = 4;

/// Turns a .wat, .wast or .wasm file into a checked binary module. Nothing is executed.
pub fn compile(src: &[u8], kind: i32) -> Result<Vec<u8>, String> {
    let wasm = match kind {
        KIND_WASM => {
            if src.len() > MAX_WASM { return Err("module_too_big".into()); }
            src.to_vec()
        }
        KIND_WAT | KIND_WAST => {
            if src.len() > MAX_SOURCE { return Err("source_too_big".into()); }
            let text = std::str::from_utf8(src).map_err(|_| "source_not_utf8".to_string())?;
            // the text parsers recurse on nesting: refuse absurd depth before they see it
            let mut depth = 0i32;
            for b in text.bytes() {
                if b == b'(' { depth += 1; if depth > 200 { return Err("source_too_deep".into()); } }
                if b == b')' { depth -= 1; }
            }
            if kind == KIND_WAT {
                wat::parse_str(text).map_err(|e| format!("wat: {e}"))?
            } else {
                first_module_of_wast(text)?
            }
        }
        _ => return Err("unknown_kind".into()),
    };
    if wasm.len() > MAX_WASM { return Err("module_too_big".into()); }
    let engine = engine();
    Module::new(&engine, &wasm[..]).map_err(|e| format!("invalid: {e}"))?;
    Ok(wasm)
}

/// .wast is a test script: only its first (module ...) is taken, assertions and invokes are never run.
fn first_module_of_wast(text: &str) -> Result<Vec<u8>, String> {
    use wast::parser::{parse, ParseBuffer};
    use wast::{Wast, WastDirective};
    let buf = ParseBuffer::new(text).map_err(|e| format!("wast: {e}"))?;
    let script = parse::<Wast>(&buf).map_err(|e| format!("wast: {e}"))?;
    for d in script.directives {
        if let WastDirective::Module(mut m) = d {
            return m.encode().map_err(|e| format!("wast: {e}"));
        }
    }
    Err("wast_has_no_module".into())
}

fn engine() -> Engine {
    let mut c = Config::default();
    c.consume_fuel(true);
    c.enforced_limits(EnforcedLimits::strict());
    c.set_max_recursion_depth(64);
    c.wasm_multi_memory(false);
    c.wasm_tail_call(false);
    c.wasm_custom_page_sizes(false);
    c.wasm_wide_arithmetic(false);
    Engine::new(&c)
}

pub struct Host {
    limits: StoreLimits,
    time_ms: i32,
    colors: [i32; SLOTS],
    params: [f32; SLOTS],
    out: Vec<i32>,
}

fn push(c: &mut Caller<'_, Host>, op: i32, args: [i32; 6]) -> Result<(), Error> {
    let out = &mut c.data_mut().out;
    if out.len() >= MAX_COMMANDS * RECORD { return Err(Error::new("too_many_commands")); }
    out.push(op);
    out.extend_from_slice(&args);
    Ok(())
}

fn num(v: f32) -> Result<i32, Error> {
    if !v.is_finite() { return Err(Error::new("not_a_number")); }
    Ok(v.clamp(-10_000.0, 10_000.0).to_bits() as i32)
}

fn element(e: i32) -> Result<i32, Error> {
    if !(0..MAX_ELEMENTS).contains(&e) { return Err(Error::new("bad_element")); }
    Ok(e)
}

fn linker(engine: &Engine) -> Result<Linker<Host>, Error> {
    let mut l = Linker::<Host>::new(engine);
    l.func_wrap("gift", "time_ms", |c: Caller<'_, Host>| c.data().time_ms)?;
    l.func_wrap("gift", "color", |c: Caller<'_, Host>, slot: i32| -> i32 {
        usize::try_from(slot).ok().and_then(|i| c.data().colors.get(i).copied()).unwrap_or(0)
    })?;
    l.func_wrap("gift", "param", |c: Caller<'_, Host>, slot: i32| -> f32 {
        usize::try_from(slot).ok().and_then(|i| c.data().params.get(i).copied()).unwrap_or(0.0)
    })?;
    l.func_wrap("gift", "set", |mut c: Caller<'_, Host>, e: i32, prop: i32, v: f32| -> Result<(), Error> {
        if !(0..6).contains(&prop) { return Err(Error::new("bad_property")); }
        let a = [element(e)?, prop, num(v)?, 0, 0, 0];
        push(&mut c, OP_SET, a)
    })?;
    l.func_wrap("gift", "tint", |mut c: Caller<'_, Host>, e: i32, argb: i32| -> Result<(), Error> {
        let a = [element(e)?, argb, 0, 0, 0, 0];
        push(&mut c, OP_TINT, a)
    })?;
    l.func_wrap("gift", "particle", |mut c: Caller<'_, Host>, x: f32, y: f32, r: f32, argb: i32| -> Result<(), Error> {
        let a = [num(x)?, num(y)?, num(r)?, argb, 0, 0];
        push(&mut c, OP_PARTICLE, a)
    })?;
    l.func_wrap("gift", "rect", |mut c: Caller<'_, Host>, x: f32, y: f32, w: f32, h: f32, argb: i32| -> Result<(), Error> {
        let a = [num(x)?, num(y)?, num(w)?, num(h)?, argb, 0];
        push(&mut c, OP_RECT, a)
    })?;
    Ok(l)
}

pub struct Sandbox {
    store: Store<Host>,
    frame: TypedFunc<i32, i32>,
    event: Option<TypedFunc<(i32, f32, f32), ()>>,
    dead: bool,
}

pub struct Frame {
    /// milliseconds until the module wants the next frame; 0 = only after a change or an event
    pub next_ms: i32,
    pub commands: Vec<i32>,
}

impl Sandbox {
    pub fn new(wasm: &[u8]) -> Result<Sandbox, String> {
        if wasm.len() > MAX_WASM { return Err("module_too_big".into()); }
        let engine = engine();
        let module = Module::new(&engine, wasm).map_err(|e| format!("invalid: {e}"))?;
        let host = Host {
            limits: StoreLimitsBuilder::new()
                .memory_size(MAX_MEMORY)
                .memories(1)
                .tables(1)
                .table_elements(1024)
                .instances(1)
                .build(),
            time_ms: 0,
            colors: [0; SLOTS],
            params: [0.0; SLOTS],
            out: Vec::new(),
        };
        let mut store = Store::new(&engine, host);
        store.limiter(|h| &mut h.limits);
        store.set_fuel(FUEL_INIT).map_err(|e| e.to_string())?;
        let instance = linker(&engine)
            .map_err(|e| e.to_string())?
            .instantiate_and_start(&mut store, &module)
            .map_err(|e| format!("link: {e}"))?;
        let frame = instance.get_typed_func::<i32, i32>(&store, "gift_frame").map_err(|_| "no_gift_frame".to_string())?;
        let event = match instance.get_func(&store, "gift_event") {
            Some(f) => Some(f.typed::<(i32, f32, f32), ()>(&store).map_err(|_| "bad_gift_event".to_string())?),
            None => None,
        };
        if instance.get_func(&store, "gift_init").is_some() {
            let init = instance.get_typed_func::<(), ()>(&store, "gift_init").map_err(|_| "bad_gift_init".to_string())?;
            init.call(&mut store, ()).map_err(|e| format!("trap: {e}"))?;
            store.data_mut().out.clear();
        }
        Ok(Sandbox { store, frame, event, dead: false })
    }

    fn prepare(&mut self, time_ms: i32, colors: &[i32], params: &[f32]) -> Result<(), String> {
        if self.dead { return Err("module_stopped".into()); }
        let h = self.store.data_mut();
        h.time_ms = time_ms;
        h.colors = [0; SLOTS];
        h.params = [0.0; SLOTS];
        for (d, s) in h.colors.iter_mut().zip(colors) { *d = *s; }
        for (d, s) in h.params.iter_mut().zip(params) { *d = *s; }
        h.out.clear();
        self.store.set_fuel(FUEL_CALL).map_err(|e| e.to_string())
    }

    /// Runs gift_event (when there is an event) and gift_frame. Any trap stops the module for good.
    pub fn frame(&mut self, time_ms: i32, colors: &[i32], params: &[f32], event: Option<(i32, f32, f32)>) -> Result<Frame, String> {
        self.prepare(time_ms, colors, params)?;
        let result = (|| -> Result<i32, Error> {
            if let (Some(ev), Some((t, x, y))) = (self.event, event) {
                ev.call(&mut self.store, (t, x, y))?;
            }
            self.frame.call(&mut self.store, time_ms)
        })();
        match result {
            Ok(next) => Ok(Frame {
                next_ms: if next <= 0 { 0 } else { next.clamp(33, 60_000) },
                commands: std::mem::take(&mut self.store.data_mut().out),
            }),
            Err(e) => {
                self.dead = true;
                self.store.data_mut().out.clear();
                Err(format!("trap: {e}"))
            }
        }
    }
}

mod jni_api;
