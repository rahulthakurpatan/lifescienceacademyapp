#!/usr/bin/env python3
"""Copy and verify the exact published chapters in the Academy manifest."""
import json, pathlib, shutil, sys, hashlib, subprocess, re, xml.etree.ElementTree as ET
root=pathlib.Path(sys.argv[1]).resolve()
assets=pathlib.Path("app/src/main/assets").resolve()
manifest=json.loads((assets/"notes/manifest.json").read_text())
nodes=[c for u in manifest["units"] for s in u["subunits"] for c in s["chapters"]]
assert subprocess.check_output(["git","-C",str(root),"rev-parse","HEAD"],text=True).strip()==manifest["sourceCommit"], "source snapshot mismatch"
menu=(root/"index.html").read_text(encoding="utf-8")
rows=re.findall(r'<span class="topic-code">(\d+\.[A-Z]+\.\d+)</span>\s*<span>\s*<strong>(.*?)</strong>',menu,re.S)
assert len(rows)==710 and len({i for i,_ in rows})==710
menu_paths={i:(re.search(r'href="([^"]+)"',body).group(1) if re.search(r'href="([^"]+)"',body) else "") for i,body in rows}
urls={x.text.strip() for x in ET.parse(root/"sitemap.xml").getroot().findall(".//{*}loc") if x.text}
assert set(menu_paths)=={c["nodeId"] for c in nodes}
for c in nodes:
    p=menu_paths[c["nodeId"]]
    assert p==c["sourcePath"], c["nodeId"]
    if p:
        assert c["assetPath"]=="notes/academy/"+p and c["publicationStatus"]=="published"
        assert "https://rahulthakurpatan.github.io/lifescienceacademy/"+p in urls, c["nodeId"]
    else:
        assert c["assetPath"]=="" and c["publicationStatus"]=="pending"

assert len(manifest["units"])==14 and len(nodes)==len({c["nodeId"] for c in nodes})==710
assert sum(len(u["subunits"]) for u in manifest["units"])==96
assert all(c["publicationStatus"]=="published" and c["assetPath"] for c in nodes), "app catalog must contain developed chapters only"
report={"sourceCommit":manifest["sourceCommit"],"nodes":len(nodes),"published":0,"pending":0,"bytes":0,"files":[]}
for c in nodes:
    if not c["assetPath"]:
        assert c["publicationStatus"]=="pending"
        report["pending"]+=1
        continue
    src=(root/c["sourcePath"]).resolve()
    dst=(assets/c["assetPath"]).resolve()
    assert src.is_relative_to(root) and dst.is_relative_to(assets)
    assert src.is_file() and src.suffix==".html", c["nodeId"]
    data=src.read_bytes()
    assert b"<html" in data.lower() and b"</html>" in data.lower(), c["nodeId"]
    dst.parent.mkdir(parents=True,exist_ok=True)
    shutil.copyfile(src,dst)
    report["published"]+=1
    report["bytes"]+=len(data)
    report["files"].append({"nodeId":c["nodeId"],"path":c["assetPath"],"sha256":hashlib.sha256(data).hexdigest()})
assert report["published"]==710 and report["pending"]==0
pathlib.Path("academy-bundle-audit.json").write_text(json.dumps(report,indent=2))
print({k:v for k,v in report.items() if k!="files"})
