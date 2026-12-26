import sys, struct, ctypes
from ctypes import wintypes

RT_ICON = 3
RT_GROUP_ICON = 14

def embed_ico(exe_path, ico_path, group_id=1):
    with open(ico_path, "rb") as f:
        ico = f.read()
    reserved, typ, count = struct.unpack_from("<HHH", ico, 0)
    assert typ == 1 and count > 0, "Invalid ICO file"
    entries = []
    grp = bytearray(struct.pack("<HHH", 0, 1, count))
    for i in range(count):
        w, h, colors, rsv, planes, bpp, size, offset = struct.unpack_from("<BBBBHHII", ico, 6 + i * 16)
        data = ico[offset:offset + size]
        icon_id = i + 1
        entries.append((icon_id, data))
        grp += struct.pack("<BBBBHHIH", w, h, colors, rsv, planes, bpp, size, icon_id)

    k32 = ctypes.WinDLL("kernel32", use_last_error=True)
    k32.BeginUpdateResourceW.argtypes = [wintypes.LPCWSTR, wintypes.BOOL]
    k32.BeginUpdateResourceW.restype = wintypes.HANDLE
    k32.UpdateResourceW.argtypes = [wintypes.HANDLE, ctypes.c_void_p, ctypes.c_void_p, wintypes.WORD, wintypes.LPVOID, wintypes.DWORD]
    k32.UpdateResourceW.restype = wintypes.BOOL
    k32.EndUpdateResourceW.argtypes = [wintypes.HANDLE, wintypes.BOOL]
    k32.EndUpdateResourceW.restype = wintypes.BOOL

    h_res = k32.BeginUpdateResourceW(exe_path, False)
    if not h_res:
        raise OSError(ctypes.get_last_error(), "BeginUpdateResourceW failed")
    try:
        for icon_id, data in entries:
            ok = k32.UpdateResourceW(h_res, ctypes.c_void_p(RT_ICON), ctypes.c_void_p(icon_id), 1033, data, len(data))
            if not ok:
                raise OSError(ctypes.get_last_error(), f"UpdateResourceW icon {icon_id} failed")
        ok = k32.UpdateResourceW(h_res, ctypes.c_void_p(RT_GROUP_ICON), ctypes.c_void_p(group_id), 1033, bytes(grp), len(grp))
        if not ok:
            raise OSError(ctypes.get_last_error(), "UpdateResourceW group failed")
    except Exception:
        k32.EndUpdateResourceW(h_res, True)
        raise
    if not k32.EndUpdateResourceW(h_res, False):
        raise OSError(ctypes.get_last_error(), "EndUpdateResourceW failed")
    print(f"Embedded {count} icon frames into {exe_path}")

if __name__ == "__main__":
    embed_ico(sys.argv[1], sys.argv[2])
