"""
Wiskey Patcher — Binary XML Settings Patcher
Relocates Whisper (gboard_patches_entry) to the very top of the settings list (above Languages),
updates its title to 'Whisper  NEW', sets icon to monochrome ic_gemini_sparkle (0x7f080787),
updates intent targetPackage to 'com.mdhameeali.wiskey', and removes pixelboard_updates_entry.

Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)
"""

import struct
from typing import Dict, List, Optional, Tuple, Any


def patch_binary_settings_xml(data: bytes) -> bytes:
    """
    Parses Android binary XML (res/B_o.xml or res/IeH.xml), updates string pool with 'Whisper  NEW',
    relocates gboard_patches_entry to the top of the list right above LanguageSettingFragment,
    sets title to 'Whisper  NEW' and icon to 0x7f080787 (ic_gemini_sparkle monochrome icon),
    updates intent targetPackage to com.mdhameeali.wiskey, and removes pixelboard_updates_entry.
    """
    if len(data) < 36:
        return data

    magic, hsz, fsz = struct.unpack("<HHI", data[:8])
    if magic != 0x0003: # RES_XML_TYPE
        return data

    # 1. Parse string pool
    sp_type, sp_hsz, sp_csz = struct.unpack("<HHI", data[8:16])
    if sp_type != 0x0001:
        return data

    scnt, style_cnt, flags, s_start, st_start = struct.unpack("<IIIII", data[16:36])
    offsets = [struct.unpack("<I", data[36 + i * 4 : 40 + i * 4])[0] for i in range(scnt)]
    strings: List[str] = []
    pool_bytes = data[8 + s_start : 8 + sp_csz]

    for off in offsets:
        idx = off
        if idx >= len(pool_bytes):
            strings.append("")
            continue
        u16len = pool_bytes[idx]
        idx += 1
        if u16len & 0x80:
            if idx < len(pool_bytes):
                u16len = ((u16len & 0x7F) << 8) | pool_bytes[idx]
                idx += 1
        if idx >= len(pool_bytes):
            strings.append("")
            continue
        u8len = pool_bytes[idx]
        idx += 1
        if u8len & 0x80:
            if idx < len(pool_bytes):
                u8len = ((u8len & 0x7F) << 8) | pool_bytes[idx]
                idx += 1
        if idx + u8len <= len(pool_bytes):
            s = pool_bytes[idx : idx + u8len].decode("utf-8", errors="replace")
        else:
            s = ""
        strings.append(s)

    whisper_str = "Whisper  NEW"
    if whisper_str in strings:
        whisper_idx = strings.index(whisper_str)
    else:
        whisper_idx = len(strings)
        strings.append(whisper_str)

    target_pkg = "com.mdhameeali.wiskey"
    if target_pkg in strings:
        target_pkg_idx = strings.index(target_pkg)
    else:
        target_pkg_idx = len(strings)
        strings.append(target_pkg)

    # Rebuild string pool chunk
    def build_sp(str_list: List[str], sp_flags: int) -> bytearray:
        str_offsets: List[int] = []
        str_data = bytearray()
        for s in str_list:
            str_offsets.append(len(str_data))
            enc = s.encode("utf-8")
            u16len = len(s)
            u8len = len(enc)
            if u16len > 127:
                str_data.append(0x80 | ((u16len >> 8) & 0x7F))
                str_data.append(u16len & 0xFF)
            else:
                str_data.append(u16len)
            if u8len > 127:
                str_data.append(0x80 | ((u8len >> 8) & 0x7F))
                str_data.append(u8len & 0xFF)
            else:
                str_data.append(u8len)
            str_data.extend(enc)
            str_data.append(0)
        while len(str_data) % 4 != 0:
            str_data.append(0)
        hdr_sz = 28
        off_sz = len(str_offsets) * 4
        s_st = hdr_sz + off_sz
        c_sz = s_st + len(str_data)
        out = bytearray()
        out.extend(struct.pack("<HHI", 0x0001, hdr_sz, c_sz))
        out.extend(struct.pack("<IIIII", len(str_list), 0, sp_flags, s_st, 0))
        for o in str_offsets:
            out.extend(struct.pack("<I", o))
        out.extend(str_data)
        return out

    new_sp = build_sp(strings, flags)

    # 2. Extract resource map
    sp_chunk_sz = struct.unpack("<I", data[12:16])[0]
    res_map_start = 8 + sp_chunk_sz
    res_map_sz = struct.unpack("<I", data[res_map_start + 4 : res_map_start + 8])[0]
    nodes_start = res_map_start + res_map_sz
    res_map_bytes = data[res_map_start:nodes_start]

    # 3. Parse node chunks
    offset = nodes_start
    chunks = []
    while offset < len(data):
        ctype, chsz, csize = struct.unpack("<HHI", data[offset : offset + 8])
        raw = data[offset : offset + csize]
        chunks.append({
            "type": ctype,
            "size": csize,
            "bytes": bytearray(raw),
        })
        offset += csize

    if not chunks:
        return data

    def parse_elem(idx: int) -> Tuple[Dict[str, Any], int]:
        start_ch = chunks[idx]
        idx += 1
        elem_children = []
        while idx < len(chunks):
            ch = chunks[idx]
            if ch["type"] == 0x0102: # START_ELEMENT
                sub_elem, idx = parse_elem(idx)
                elem_children.append(sub_elem)
            elif ch["type"] == 0x0103: # END_ELEMENT
                end_ch = ch
                idx += 1
                return {"start": start_ch, "children": elem_children, "end": end_ch}, idx
            else:
                idx += 1
        return {"start": start_ch, "children": elem_children, "end": None}, idx

    start_ns = chunks[0]
    end_ns = chunks[-1]
    root, _ = parse_elem(1)

    def get_attr_raw_val(elem_start_ch: Dict[str, Any], attr_name_query: str):
        ch0 = elem_start_ch
        line, comment, ns, name, attr_start, attr_sz, attr_cnt, id_idx, cl_idx, st_idx = struct.unpack(
            "<IIIIHHHHHH", ch0["bytes"][8:36]
        )
        for a_i in range(attr_cnt):
            a_off = 36 + a_i * 20
            ans, aname, araw, asz, ares, atype, adata = struct.unpack(
                "<IIIHBB I", ch0["bytes"][a_off : a_off + 20]
            )
            attr_name = strings[aname] if aname < len(strings) else ""
            if attr_name == attr_name_query:
                raw_str = strings[araw] if (araw != 0xFFFFFFFF and araw < len(strings)) else ""
                return atype, adata, raw_str
        return None, None, None

    def get_tag_name(elem_start_ch: Dict[str, Any]) -> str:
        name_idx = struct.unpack("<I", elem_start_ch["bytes"][20:24])[0]
        return strings[name_idx] if name_idx < len(strings) else ""

    # Find and extract patches_elem and remove updates_elem
    patches_elem: Optional[Dict[str, Any]] = None

    def extract_and_remove(parent_children: List[Dict[str, Any]]):
        nonlocal patches_elem
        to_remove = []
        for i, child in enumerate(parent_children):
            k_type, k_data, k_str = get_attr_raw_val(child["start"], "key")
            if k_str == "gboard_patches_entry":
                patches_elem = child
                to_remove.append(i)
            elif k_str == "pixelboard_updates_entry":
                to_remove.append(i)
            else:
                extract_and_remove(child["children"])
        for i in reversed(to_remove):
            del parent_children[i]

    extract_and_remove(root["children"])

    # If any PreferenceCategory became empty, remove it
    root["children"] = [
        c for c in root["children"]
        if not ("Category" in get_tag_name(c["start"]) and len(c["children"]) == 0)
    ]

    # Patch patches_elem: title = 'Whisper  NEW', icon = 0x7f080787 (ic_gemini_sparkle monochrome icon)
    if patches_elem:
        ch0 = patches_elem["start"]
        line, comment, ns, name, attr_start, attr_sz, attr_cnt, id_idx, cl_idx, st_idx = struct.unpack(
            "<IIIIHHHHHH", ch0["bytes"][8:36]
        )
        for a_i in range(attr_cnt):
            a_off = 36 + a_i * 20
            ans, aname, araw, asz, ares, atype, adata = struct.unpack(
                "<IIIHBB I", ch0["bytes"][a_off : a_off + 20]
            )
            attr_name = strings[aname] if aname < len(strings) else ""
            if attr_name == "icon":
                # Set icon to 0x7f080787 (ic_gemini_sparkle monochrome vector icon)
                ch0["bytes"][a_off + 14] = 0x00  # res0 = 0
                ch0["bytes"][a_off + 15] = 0x01  # dataType = TYPE_REFERENCE (0x01)
                ch0["bytes"][a_off + 16 : a_off + 20] = struct.pack("<I", 0x7F080787)
            elif attr_name == "title":
                # Set title to whisper_idx ("Whisper  NEW") as TYPE_STRING
                ch0["bytes"][a_off + 8 : a_off + 12] = struct.pack("<I", whisper_idx)
                ch0["bytes"][a_off + 14] = 0x00  # res0 = 0
                ch0["bytes"][a_off + 15] = 0x03  # dataType = TYPE_STRING (0x03)
                ch0["bytes"][a_off + 16 : a_off + 20] = struct.pack("<I", whisper_idx)

        # Update intent targetPackage to com.mdhameeali.wiskey
        for child in patches_elem.get("children", []):
            tag = get_tag_name(child["start"])
            if tag == "intent":
                i_start = child["start"]
                _, _, _, _, _, _, i_attr_cnt, _, _, _ = struct.unpack("<IIIIHHHHHH", i_start["bytes"][8:36])
                for i_a in range(i_attr_cnt):
                    ia_off = 36 + i_a * 20
                    _, ia_name, _, _, _, _, _ = struct.unpack("<IIIHBB I", i_start["bytes"][ia_off : ia_off + 20])
                    ia_attr_name = strings[ia_name] if ia_name < len(strings) else ""
                    if ia_attr_name == "targetPackage":
                        i_start["bytes"][ia_off + 8 : ia_off + 12] = struct.pack("<I", target_pkg_idx)
                        i_start["bytes"][ia_off + 14] = 0x00  # res0 = 0
                        i_start["bytes"][ia_off + 15] = 0x03  # dataType = TYPE_STRING (0x03)
                        i_start["bytes"][ia_off + 16 : ia_off + 20] = struct.pack("<I", target_pkg_idx)

        # Relocate patches_elem right before LanguageSettingFragment (top of the list, above Languages)
        def insert_before_languages(parent_children: List[Dict[str, Any]]) -> bool:
            for i, child in enumerate(parent_children):
                f_type, f_data, f_str = get_attr_raw_val(child["start"], "fragment")
                if f_str and "LanguageSettingFragment" in f_str:
                    parent_children.insert(i, patches_elem)
                    return True
                if insert_before_languages(child["children"]):
                    return True
            return False

        if not insert_before_languages(root["children"]):
            if root["children"] and "Category" in get_tag_name(root["children"][0]["start"]):
                root["children"][0]["children"].insert(0, patches_elem)
            else:
                root["children"].insert(0, patches_elem)

    def serialize_elem(elem: Dict[str, Any]) -> bytearray:
        b = bytearray()
        b.extend(elem["start"]["bytes"])
        for ch in elem["children"]:
            b.extend(serialize_elem(ch))
        if elem["end"]:
            b.extend(elem["end"]["bytes"])
        return b

    new_nodes = bytearray()
    new_nodes.extend(start_ns["bytes"])
    new_nodes.extend(serialize_elem(root))
    new_nodes.extend(end_ns["bytes"])

    new_file_sz = 8 + len(new_sp) + len(res_map_bytes) + len(new_nodes)
    new_xml = bytearray()
    new_xml.extend(struct.pack("<HHI", 0x0003, 8, new_file_sz))
    new_xml.extend(new_sp)
    new_xml.extend(res_map_bytes)
    new_xml.extend(new_nodes)
    return bytes(new_xml)
