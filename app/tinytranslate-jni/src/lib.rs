// JNI bridge for tinytranslate.
// Kotlin side: TinyEngine.kt maps every function below.
// Native handles are raw pointers passed as jlong; Kotlin must call the matching release.
//
// The crate links without the JNI headers: we reach JNIEnv's function table by index.
// Android's JNIEnv is stable for these indices (GetStringUTFChars=169, ReleaseStringUTFChars=170,
// NewStringUTF=167). Only these three are used.

#![allow(non_snake_case)]

use std::ffi::{CStr, CString};
use std::os::raw::{c_char, c_long};
use std::sync::Arc;

use tinytranslate::{SharedCore, Translator, TranslateOptions};

type Env = *mut std::ffi::c_void;
type JObject = *mut std::ffi::c_void;

const NEW_STRING_UTF: usize = 167;
const GET_STRING_UTF_CHARS: usize = 169;
const RELEASE_STRING_UTF_CHARS: usize = 170;

unsafe fn env_table(env: Env) -> *mut *mut std::ffi::c_void {
    let env_ptr = env as *mut *mut *mut std::ffi::c_void;
    unsafe { *env_ptr }
}

/// Read a Java String's modified-UTF8 bytes as a Rust String.
/// Returns an empty string when the input is null.
unsafe fn jstring_to_rust(env: Env, s: JObject) -> String {
    if s.is_null() { return String::new(); }
    let table = unsafe { env_table(env) };
    let get: unsafe extern "C" fn(Env, JObject, *mut std::ffi::c_void) -> *const c_char =
        unsafe { std::mem::transmute(*table.add(GET_STRING_UTF_CHARS)) };
    let release: unsafe extern "C" fn(Env, JObject, *const c_char) =
        unsafe { std::mem::transmute(*table.add(RELEASE_STRING_UTF_CHARS)) };
    let ptr = unsafe { get(env, s, std::ptr::null_mut()) };
    if ptr.is_null() { return String::new(); }
    let bytes = unsafe { CStr::from_ptr(ptr) }.to_bytes();
    let mut text = String::with_capacity(bytes.len());
    // JNI's "modified UTF-8" differs from standard UTF-8 only for U+0000 and 4-byte sequences;
    // tinytranslate inputs are normal text, so a lossy decode is fine for the rare edge cases.
    text.push_str(&String::from_utf8_lossy(bytes));
    unsafe { release(env, s, ptr) };
    text
}

/// Build a java.lang.String from UTF-8 bytes. Returns null when creation fails.
unsafe fn rust_to_jstring(env: Env, text: &str) -> JObject {
    let table = unsafe { env_table(env) };
    let new: unsafe extern "C" fn(Env, *const c_char) -> JObject =
        unsafe { std::mem::transmute(*table.add(NEW_STRING_UTF)) };
    let c = CString::new(text).unwrap_or_else(|_| CString::new("").unwrap());
    unsafe { new(env, c.as_ptr()) }
}

/// Load core.ttpack from [path]. Returns a non-zero handle on success, 0 on failure.
#[no_mangle]
pub unsafe extern "C" fn Java_io_github_professorengineergit_tentako_features_translate_TinyEngine_nativeCoreLoad(
    _env: Env, _obj: JObject, path: JObject,
) -> c_long {
    let p = unsafe { jstring_to_rust(_env, path) };
    match SharedCore::from_file(&p) {
        Ok(core) => Box::into_raw(Box::new(Arc::new(core))) as c_long,
        Err(_) => 0,
    }
}

/// Release a core handle previously returned by nativeCoreLoad.
#[no_mangle]
pub unsafe extern "C" fn Java_io_github_professorengineergit_tentako_features_translate_TinyEngine_nativeCoreRelease(
    _env: Env, _obj: JObject, handle: c_long,
) {
    if handle == 0 { return; }
    unsafe { drop(Box::from_raw(handle as *mut Arc<SharedCore>)) };
}

/// Load a directed translator (src→tgt) sharing an existing core handle.
/// [threads] <= 0 keeps single-threaded execution.
#[no_mangle]
pub unsafe extern "C" fn Java_io_github_professorengineergit_tentako_features_translate_TinyEngine_nativeTranslatorLoad(
    _env: Env, _obj: JObject,
    core_handle: c_long,
    src_emb: JObject, src_in: JObject, tgt_emb: JObject, tgt_out: JObject,
    threads: i32,
) -> c_long {
    if core_handle == 0 { return 0; }
    let core_arc: &Arc<SharedCore> = unsafe { &*(core_handle as *const Arc<SharedCore>) };
    let (a, b, c, d) = unsafe {
        (
            jstring_to_rust(_env, src_emb),
            jstring_to_rust(_env, src_in),
            jstring_to_rust(_env, tgt_emb),
            jstring_to_rust(_env, tgt_out),
        )
    };
    match Translator::load_with_core(Arc::clone(core_arc), a, b, c, d) {
        Ok(mut tr) => {
            if threads > 0 { tr.set_threads(threads as usize); }
            Box::into_raw(Box::new(tr)) as c_long
        }
        Err(_) => 0,
    }
}

/// Release a translator handle previously returned by nativeTranslatorLoad.
#[no_mangle]
pub unsafe extern "C" fn Java_io_github_professorengineergit_tentako_features_translate_TinyEngine_nativeTranslatorRelease(
    _env: Env, _obj: JObject, handle: c_long,
) {
    if handle == 0 { return; }
    unsafe { drop(Box::from_raw(handle as *mut Translator)) };
}

/// Translate [text] using the translator at [handle].
/// [is_html]: 1 to preserve the HTML tag subset tinytranslate understands.
#[no_mangle]
pub unsafe extern "C" fn Java_io_github_professorengineergit_tentako_features_translate_TinyEngine_nativeTranslate(
    env: Env, _obj: JObject, handle: c_long, text: JObject, is_html: i32,
) -> JObject {
    if handle == 0 {
        return unsafe { rust_to_jstring(env, "") };
    }
    let tr: &Translator = unsafe { &*(handle as *const Translator) };
    let input = unsafe { jstring_to_rust(env, text) };
    let opt = TranslateOptions { is_html: is_html != 0, ..Default::default() };
    let out = tr.translate_with_options(&input, opt);
    unsafe { rust_to_jstring(env, &out) }
}

/// Kept for API symmetry: Java String locals are freed with the frame.
#[no_mangle]
pub unsafe extern "C" fn Java_io_github_professorengineergit_tentako_features_translate_TinyEngine_nativeStringRelease(
    _env: Env, _obj: JObject, _ptr: c_long,
) {
}
