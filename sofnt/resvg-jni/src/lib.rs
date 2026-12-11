// SoFntGram: SVG -> RGBA for bubble styles (FR-22). Java: com.sofnt.messenger.bubbles.SofntResvg.nativeRender
use jni::objects::{JByteArray, JClass};
use jni::sys::{jint, jbyteArray};
use jni::JNIEnv;
use resvg::{tiny_skia, usvg};

fn render(data: &[u8], w: u32, h: u32) -> Option<Vec<u8>> {
    if w == 0 || h == 0 || w > 4096 || h > 4096 {
        return None;
    }
    let opt = usvg::Options::default();
    let tree = usvg::Tree::from_data(data, &opt).ok()?;
    let mut pixmap = tiny_skia::Pixmap::new(w, h)?;
    let size = tree.size();
    let sx = w as f32 / size.width();
    let sy = h as f32 / size.height();
    resvg::render(&tree, tiny_skia::Transform::from_scale(sx, sy), &mut pixmap.as_mut());
    Some(pixmap.take()) // RGBA, premultiplied: the same layout as Android ARGB_8888
}

#[no_mangle]
pub extern "system" fn Java_com_sofnt_messenger_bubbles_SofntResvg_nativeRender<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    svg: JByteArray<'a>,
    w: jint,
    h: jint,
) -> jbyteArray {
    let out = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let data = env.convert_byte_array(&svg).ok()?;
        render(&data, w as u32, h as u32)
    }))
    .ok()
    .flatten();
    match out {
        Some(v) => match env.byte_array_from_slice(&v) {
            Ok(a) => a.into_raw(),
            Err(_) => std::ptr::null_mut(),
        },
        None => std::ptr::null_mut(),
    }
}
