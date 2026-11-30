Life Science Academy — Native Offline Notes Bundle
===================================================

Drop your exported HTML notes from your GitHub repository directly into this
folder (app/src/main/assets/notes/) and register their paths in manifest.json.

Once bundled inside app/src/main/assets/notes/, the Android app compiles them
natively into the APK and indexes them into the local Room SQLite database on
first launch — requiring zero internet access and zero dependency on GitHub!

Folder convention:
  assets/notes/manifest.json
  assets/notes/unit01/u01_s01_c01.html
  assets/notes/unit01/u01_s01_c02.html
  ...
