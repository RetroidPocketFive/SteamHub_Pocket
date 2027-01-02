# Fixed signing key (do once)

1. `keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug"`
2. `base64 -w0 debug.keystore`
3. Save the output as the repository secret `DEBUG_KEYSTORE_BASE64`. Do not commit the key file.

Installing the first build with this key still needs the old app uninstalled.
