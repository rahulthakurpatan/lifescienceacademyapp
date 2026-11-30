#!/usr/bin/env python3
"""Copy and verify the exact published chapters in the Academy manifest."""
import json, pathlib, shutil, sys, hashlib
root=pathlib.Path(sys.argv[1]).resolve()
assets=pathlib.Path("app/src/main/assets").resolve()
manifest=json.loads((assets/"notes/manifest.json").read_text())
nodes=[c for u in manifest["units"] for s in u["subunits"] for c in s["chapters"]]
assert len(manifest["units"])==14 and len(nodes)==len({c["nodeId"] for c in nodes})==723
assert sum(len(u["subunits"]) for u in manifest["units"])==97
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
assert report["published"]==654 and report["pending"]==69
pathlib.Path("academy-bundle-audit.json").write_text(json.dumps(report,indent=2))
print({k:v for k,v in report.items() if k!="files"})
