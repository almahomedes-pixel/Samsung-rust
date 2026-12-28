use jni::JNIEnv;
use jni::objects::{JClass, JString};
use jni::sys::{jfloat, jint, jstring};
use serde::{Deserialize, Serialize};
use std::sync::Mutex;

#[derive(Serialize, Deserialize, Clone, Debug, PartialEq)]
pub enum SnapMode {
    Floating,
    Maximized,
    LeftHalf,
    RightHalf,
    Minimized,
}

#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct DisplayProfile {
    pub label: String,
    pub width: i32,
    pub height: i32,
    pub dpi: i32,
    pub scale_factor: f32,
}

#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct WindowState {
    pub id: u32,
    pub workspace: u8,
    pub package_name: String,
    pub title: String,
    pub x: i32,
    pub y: i32,
    pub width: i32,
    pub height: i32,
    pub z_index: u32,
    pub snap_mode: SnapMode,
    pub focused: bool,
}

#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct NotificationItem {
    pub id: u32,
    pub app: String,
    pub title: String,
    pub body: String,
}

#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct SystemToggles {
    pub wifi: bool,
    pub bluetooth: bool,
    pub dnd: bool,
    pub brightness: i32,
    pub volume: i32,
    pub ime_lang: String,
    pub wallpaper_idx: i32,
}

pub struct DesktopEngine {
    pub windows: Vec<WindowState>,
    pub notifications: Vec<NotificationItem>,
    pub toggles: SystemToggles,
    pub next_id: u32,
    pub next_notif_id: u32,
    pub active_workspace: u8,
    pub clipboard_preview: String,
    pub mouse_locked: bool,
    pub display: DisplayProfile,
}

static ENGINE: Mutex<Option<DesktopEngine>> = Mutex::new(None);

fn with_engine<F, R>(f: F) -> R
where
    F: FnOnce(&mut DesktopEngine) -> R,
{
    let mut guard = ENGINE.lock().unwrap();
    if guard.is_none() {
        *guard = Some(DesktopEngine {
            windows: Vec::new(),
            notifications: Vec::new(),
            toggles: SystemToggles {
                wifi: true,
                bluetooth: true,
                dnd: false,
                brightness: 85,
                volume: 65,
                ime_lang: "ES".into(),
                wallpaper_idx: 0,
            },
            next_id: 1,
            next_notif_id: 3,
            active_workspace: 0,
            clipboard_preview: String::new(),
            mouse_locked: false,
            display: DisplayProfile {
                label: "4K UHD".into(),
                width: 3840,
                height: 2160,
                dpi: 320,
                scale_factor: 1.85,
            },
        });
    }
    f(guard.as_mut().unwrap())
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeSetDisplayProfile(
    mut env: JNIEnv,
    _class: JClass,
    label: JString,
    width: jint,
    height: jint,
    dpi: jint,
    scale_factor: jfloat,
) {
    let label_str: String = env.get_string(&label).map(|s| s.into()).unwrap_or_else(|_| "FHD".into());
    let clamped_w = width.clamp(1280, 3840);
    let clamped_h = height.clamp(720, 2160);

    with_engine(|engine| {
        engine.display = DisplayProfile {
            label: label_str,
            width: clamped_w,
            height: clamped_h,
            dpi: dpi.clamp(120, 480),
            scale_factor: scale_factor.clamp(0.75, 2.5),
        };
        let taskbar_h = (44.0 * engine.display.scale_factor) as i32;
        let usable_h = (clamped_h - taskbar_h).max(400);

        for w in engine.windows.iter_mut() {
            match w.snap_mode {
                SnapMode::Maximized => { w.x = 0; w.y = 0; w.width = clamped_w; w.height = usable_h; }
                SnapMode::LeftHalf => { w.x = 0; w.y = 0; w.width = clamped_w / 2; w.height = usable_h; }
                SnapMode::RightHalf => { w.x = clamped_w / 2; w.y = 0; w.width = clamped_w / 2; w.height = usable_h; }
                _ => {
                    if w.x + w.width > clamped_w { w.x = (clamped_w - w.width).max(0); }
                    if w.y + w.height > usable_h { w.y = (usable_h - w.height).max(0); }
                }
            }
        }
    });
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeOpenWindow(
    mut env: JNIEnv,
    _class: JClass,
    pkg: JString,
    title: JString,
) -> jint {
    let package_name: String = env.get_string(&pkg).map(|s| s.into()).unwrap_or_default();
    let title_str: String = env.get_string(&title).map(|s| s.into()).unwrap_or_default();

    with_engine(|engine| {
        let ws = engine.active_workspace;
        for w in engine.windows.iter_mut().filter(|w| w.workspace == ws) {
            w.focused = false;
        }
        let id = engine.next_id;
        engine.next_id += 1;
        let z = engine.windows.iter().map(|w| w.z_index).max().unwrap_or(0) + 1;
        let scale = engine.display.scale_factor;
        let default_w = ((760.0 * scale) as i32).min(engine.display.width - 80);
        let default_h = ((480.0 * scale) as i32).min(engine.display.height - 120);

        engine.windows.push(WindowState {
            id,
            workspace: ws,
            package_name,
            title: title_str,
            x: (60.0 * scale) as i32 + (id as i32 * 26),
            y: (40.0 * scale) as i32 + (id as i32 * 26),
            width: default_w,
            height: default_h,
            z_index: z,
            snap_mode: SnapMode::Floating,
            focused: true,
        });
        id as jint
    })
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeUpdateWindowBounds(
    _env: JNIEnv, _class: JClass, id: jint, x: jint, y: jint, width: jint, height: jint,
) {
    with_engine(|engine| {
        if let Some(w) = engine.windows.iter_mut().find(|w| w.id == id as u32) {
            w.x = x.max(0);
            w.y = y.max(0);
            w.width = width.max(320);
            w.height = height.max(220);
            w.snap_mode = SnapMode::Floating;
        }
    });
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeSnapWindow(
    _env: JNIEnv, _class: JClass, id: jint, mode_code: jint,
) {
    with_engine(|engine| {
        let disp_w = engine.display.width;
        let taskbar_h = (44.0 * engine.display.scale_factor) as i32;
        let usable_h = (engine.display.height - taskbar_h).max(400);
        if let Some(w) = engine.windows.iter_mut().find(|w| w.id == id as u32) {
            match mode_code {
                1 => { w.snap_mode = SnapMode::Maximized; w.x = 0; w.y = 0; w.width = disp_w; w.height = usable_h; }
                2 => { w.snap_mode = SnapMode::LeftHalf; w.x = 0; w.y = 0; w.width = disp_w / 2; w.height = usable_h; }
                3 => { w.snap_mode = SnapMode::RightHalf; w.x = disp_w / 2; w.y = 0; w.width = disp_w / 2; w.height = usable_h; }
                4 => { w.snap_mode = SnapMode::Minimized; w.focused = false; }
                _ => { w.snap_mode = SnapMode::Floating; }
            }
        }
    });
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeFocusWindow(_env: JNIEnv, _class: JClass, id: jint) {
    with_engine(|engine| {
        let max_z = engine.windows.iter().map(|w| w.z_index).max().unwrap_or(0) + 1;
        for w in engine.windows.iter_mut() {
            if w.id == id as u32 {
                w.focused = true;
                w.z_index = max_z;
                if w.snap_mode == SnapMode::Minimized { w.snap_mode = SnapMode::Floating; }
            } else {
                w.focused = false;
            }
        }
    });
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeCloseWindow(_env: JNIEnv, _class: JClass, id: jint) {
    with_engine(|engine| { engine.windows.retain(|w| w.id != id as u32); });
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeSetWorkspace(_env: JNIEnv, _class: JClass, ws: jint) {
    with_engine(|engine| { engine.active_workspace = (ws.clamp(0, 1)) as u8; });
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativePushNotification(
    mut env: JNIEnv, _class: JClass, app: JString, title: JString, body: JString,
) {
    let a: String = env.get_string(&app).map(|s| s.into()).unwrap_or_default();
    let t: String = env.get_string(&title).map(|s| s.into()).unwrap_or_default();
    let b: String = env.get_string(&body).map(|s| s.into()).unwrap_or_default();
    with_engine(|engine| {
        let id = engine.next_notif_id;
        engine.next_notif_id += 1;
        engine.notifications.insert(0, NotificationItem { id, app: a, title: t, body: b });
    });
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeClearNotifications(_env: JNIEnv, _class: JClass) {
    with_engine(|engine| { engine.notifications.clear(); });
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeGetNotificationsJson<'local>(
    env: JNIEnv<'local>, _class: JClass<'local>,
) -> jstring {
    let json = with_engine(|engine| serde_json::to_string(&engine.notifications).unwrap_or_else(|_| "[]".into()));
    env.new_string(json).unwrap().into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeUpdateToggles(
    mut env: JNIEnv, _class: JClass, wifi: jint, bt: jint, dnd: jint, brightness: jint, volume: jint, ime: JString, wallpaper_idx: jint,
) {
    let lang: String = env.get_string(&ime).map(|s| s.into()).unwrap_or_else(|_| "ES".into());
    with_engine(|engine| {
        engine.toggles = SystemToggles {
            wifi: wifi != 0,
            bluetooth: bt != 0,
            dnd: dnd != 0,
            brightness: brightness.clamp(0, 100),
            volume: volume.clamp(0, 100),
            ime_lang: lang,
            wallpaper_idx: wallpaper_idx.clamp(0, 2),
        };
    });
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeGetWindowsJson<'local>(
    env: JNIEnv<'local>, _class: JClass<'local>,
) -> jstring {
    let json = with_engine(|engine| serde_json::to_string(&engine.windows).unwrap_or_else(|_| "[]".into()));
    env.new_string(json).unwrap().into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeGetWorkspace(_env: JNIEnv, _class: JClass) -> jint {
    with_engine(|engine| engine.active_workspace as jint)
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeSetClipboardPreview(
    mut env: JNIEnv, _class: JClass, text: JString,
) {
    let val: String = env.get_string(&text).map(|s| s.into()).unwrap_or_default();
    with_engine(|engine| {
        engine.clipboard_preview = val.chars().take(160).collect();
    });
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeGetClipboardPreview<'local>(
    env: JNIEnv<'local>, _class: JClass<'local>,
) -> jstring {
    let val = with_engine(|engine| engine.clipboard_preview.clone());
    env.new_string(val).unwrap().into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeSetMouseLocked(_env: JNIEnv, _class: JClass, locked: jint) {
    with_engine(|engine| { engine.mouse_locked = locked != 0; });
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeIsMouseLocked(_env: JNIEnv, _class: JClass) -> jint {
    with_engine(|engine| if engine.mouse_locked { 1 } else { 0 })
}

#[no_mangle]
pub extern "system" fn Java_com_dexrust_desktop_RustBridge_nativeClampWindowsToCanvas(
    _env: JNIEnv, _class: JClass, canvas_w: jint, canvas_h: jint,
) {
    let max_w = canvas_w.max(320);
    let max_h = canvas_h.max(220);
    with_engine(|engine| {
        for w in engine.windows.iter_mut() {
            if w.snap_mode == SnapMode::Minimized { continue; }
            if w.width > max_w { w.width = max_w; }
            if w.height > max_h { w.height = max_h; }
            if w.x + w.width > max_w { w.x = (max_w - w.width).max(0); }
            if w.y + w.height > max_h { w.y = (max_h - w.height).max(0); }
        }
    });
}
