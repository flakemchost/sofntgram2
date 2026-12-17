use super::*;
use jni::objects::{JByteArray, JClass, JFloatArray, JIntArray};
use jni::sys::{jbyteArray, jfloat, jint, jintArray, jlong, jstring};
use jni::JNIEnv;
use std::collections::HashMap;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::Mutex;

const MAX_LIVE: usize = 8;

struct Registry { next: i64, live: Option<HashMap<i64, Sandbox>>, error: String }
static REG: Mutex<Registry> = Mutex::new(Registry { next: 1, live: None, error: String::new() });

fn reg() -> std::sync::MutexGuard<'static, Registry> {
    REG.lock().unwrap_or_else(|p| p.into_inner())
}

/// Result: first byte 0 + the module, or first byte 1 + the error text.
#[no_mangle]
pub extern "system" fn Java_com_sofnt_messenger_gifts_wasm_GiftWasmNative_compile<'a>(
    env: JNIEnv<'a>, _c: JClass<'a>, src: JByteArray<'a>, kind: jint,
) -> jbyteArray {
    let out = catch_unwind(AssertUnwindSafe(|| {
        let len = env.get_array_length(&src).map_err(|_| "jni".to_string())?;
        if len as usize > MAX_SOURCE { return Err("source_too_big".to_string()); }
        let data = env.convert_byte_array(&src).map_err(|_| "jni".to_string())?;
        compile(&data, kind)
    }))
    .unwrap_or_else(|_| Err("panic".into()));
    let bytes = match out {
        Ok(mut w) => { w.insert(0, 0); w }
        Err(e) => { let mut v = vec![1u8]; v.extend(e.bytes().take(500)); v }
    };
    env.byte_array_from_slice(&bytes).map(|a| a.into_raw()).unwrap_or(std::ptr::null_mut())
}

/// Returns a handle above 0, or 0 (then lastError says why).
#[no_mangle]
pub extern "system" fn Java_com_sofnt_messenger_gifts_wasm_GiftWasmNative_create<'a>(
    env: JNIEnv<'a>, _c: JClass<'a>, wasm: JByteArray<'a>,
) -> jlong {
    let out = catch_unwind(AssertUnwindSafe(|| {
        let data = env.convert_byte_array(&wasm).map_err(|_| "jni".to_string())?;
        Sandbox::new(&data)
    }))
    .unwrap_or_else(|_| Err("panic".into()));
    let mut r = reg();
    match out {
        Ok(s) => {
            if r.live.get_or_insert_with(HashMap::new).len() >= MAX_LIVE {
                r.error = "too_many_modules".into();
                return 0;
            }
            let id = r.next;
            r.next += 1;
            r.live.get_or_insert_with(HashMap::new).insert(id, s);
            id
        }
        Err(e) => { r.error = e; 0 }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_sofnt_messenger_gifts_wasm_GiftWasmNative_lastError<'a>(
    env: JNIEnv<'a>, _c: JClass<'a>,
) -> jstring {
    let e = reg().error.clone();
    env.new_string(e).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}

/// Result: [next_ms, records...]; null when the module failed (then lastError says why). eventType < 0 = no event.
#[no_mangle]
pub extern "system" fn Java_com_sofnt_messenger_gifts_wasm_GiftWasmNative_frame<'a>(
    env: JNIEnv<'a>, _c: JClass<'a>, handle: jlong, time_ms: jint, colors: JIntArray<'a>, params: JFloatArray<'a>,
    event_type: jint, x: jfloat, y: jfloat,
) -> jintArray {
    let out = catch_unwind(AssertUnwindSafe(|| {
        let mut c = [0i32; SLOTS];
        let mut p = [0f32; SLOTS];
        let nc = (env.get_array_length(&colors).map_err(|_| "jni")? as usize).min(SLOTS);
        let np = (env.get_array_length(&params).map_err(|_| "jni")? as usize).min(SLOTS);
        env.get_int_array_region(&colors, 0, &mut c[..nc]).map_err(|_| "jni")?;
        env.get_float_array_region(&params, 0, &mut p[..np]).map_err(|_| "jni")?;
        let ev = if event_type >= 0 { Some((event_type, x, y)) } else { None };
        let mut r = reg();
        let s = r.live.as_mut().and_then(|m| m.get_mut(&handle)).ok_or_else(|| "no_such_module".to_string())?;
        s.frame(time_ms, &c, &p, ev)
    }))
    .unwrap_or_else(|_| Err("panic".into()));
    match out {
        Ok(f) => {
            let mut v = Vec::with_capacity(f.commands.len() + 1);
            v.push(f.next_ms);
            v.extend(f.commands);
            match env.new_int_array(v.len() as i32) {
                Ok(a) if env.set_int_array_region(&a, 0, &v).is_ok() => a.into_raw(),
                _ => std::ptr::null_mut(),
            }
        }
        Err(e) => { reg().error = e; std::ptr::null_mut() }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_sofnt_messenger_gifts_wasm_GiftWasmNative_destroy<'a>(
    _env: JNIEnv<'a>, _c: JClass<'a>, handle: jlong,
) {
    if let Some(m) = reg().live.as_mut() { m.remove(&handle); }
}
