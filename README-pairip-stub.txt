pairipcore stub fix
===================
- app/src/main/jniLibs/arm64-v8a/libpairipcore.so  = small stub from archive (252KB)
- GamePackageManager always System.loadLibrary("pairipcore") for that name
- Deletes any extracted Google pairipcore under files/natives/

IMPORTANT: if your .gitignore has "*.so" or "app/src/main/jniLibs/", remove those
lines or force-add the stub:

  git add -f app/src/main/jniLibs/arm64-v8a/libpairipcore.so
