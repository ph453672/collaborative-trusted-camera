#!/usr/bin/env bash
set -Eeuo pipefail
umask 077
mkdir -p keys

if [[ ! -e keys/server.p12 ]]; then
    store=(-storetype PKCS12 -storepass:env SERVER_KEYSTORE_PASSWORD -keystore keys/server.new.p12)
    ec=(-keyalg EC -groupname secp256r1 -sigalg SHA512withECDSA)
    rm -f keys/server.new.p12

    keytool -genkeypair -alias cc-ca "${ec[@]}" "${store[@]}" -validity 1825 \
        -dname "CN=CC-Root CA" -ext bc:critical=ca:true -ext ku:critical=keyCertSign,cRLSign
    keytool -genkeypair -alias cc-server "${ec[@]}" "${store[@]}" -validity 1824 \
        -dname "CN=CC-Server, O=CC"
    keytool -certreq -alias cc-server "${store[@]}" \
        | keytool -gencert -alias cc-ca -sigalg SHA512withECDSA "${store[@]}" -validity 1824 -rfc \
            -ext bc=ca:false -ext ku=digitalSignature -ext eku=emailProtection \
        | keytool -importcert -alias cc-server -noprompt "${store[@]}"
    mv keys/server.new.p12 keys/server.p12
fi

if [[ ! -e keys/app.p12 ]]; then
    keytool -genkeypair -alias ctc -keyalg RSA -keysize 3072 -validity 10950 \
        -dname "CN=Collaborative Trusted Camera" \
        -storetype PKCS12 -storepass:env APP_KEYSTORE_PASSWORD -keystore keys/app.p12
fi

keytool -exportcert -alias cc-ca -rfc -storetype PKCS12 -keystore keys/server.p12 \
    -storepass:env SERVER_KEYSTORE_PASSWORD > keys/ca.crt
keytool -exportcert -alias ctc -storetype PKCS12 -keystore keys/app.p12 \
    -storepass:env APP_KEYSTORE_PASSWORD > keys/app.der

python3 - <<'PY'
import hashlib, re, subprocess

def replace(path, pattern, value, flags=0):
    text = open(path, encoding='utf-8').read()
    text, count = re.subn(pattern, lambda m: m[1] + value + m[2], text, flags=flags)
    assert count == 1, path
    open(path, 'w', encoding='utf-8').write(text)

certificate = open('keys/ca.crt').read().strip().replace('\r', '')
public_key = subprocess.run(['openssl', 'x509', '-pubkey', '-noout'], input=certificate, text=True,
                            capture_output=True, check=True).stdout
config = 'app/src/main/java/org/ctc/app/conf/CryptoConfig.kt'
replace(config, r'(SERVER_PUBLIC_KEY_BASE64 =\s*")[^"]*(")', ''.join(public_key.split('\n')[1:-2]))
replace(config, r'(""")-----BEGIN.*?-----END CERTIFICATE-----(""")', certificate, re.S)
replace('api/src/main/resources/application.yml', r'(signatureDigest: ")[0-9a-f]{64}(")',
        hashlib.sha256(open('keys/app.der', 'rb').read()).hexdigest())
PY
rm keys/app.der
echo "==> Keys are in keys/, app and server now use them"
