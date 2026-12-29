# Publicar una versión

La app se distribuye como APK firmado, sin tienda. Se firma con dos claves, y las dos viven **fuera del repositorio**, en `~/.irontier/`:

| Clave | Archivo | Firma | Quién la comprueba |
|---|---|---|---|
| RSA 4096 | `irontier-release.jks` | El APK | Android, al instalar |
| ML-DSA-65 (FIPS 204) | `irontier-updates.pem` | `irontier.json` | La app, antes de descargar y antes de instalar |

Sus contraseñas solo se escriben en la terminal: ni Gradle, ni la CI, ni ningún archivo las guardan.

```powershell
.\scripts\release.ps1
```

1. La primera vez, crea la clave ML-DSA-65 y pide una contraseña nueva dos veces. La mitad pública queda en `app/release-key.pub.pem`: **hay que subirla a git**, porque va dentro de la app. No es secreta.
2. Compila la release con R8 y comprueba permisos y dependencias (`verifyNetworkHygiene`).
3. La primera vez, crea la clave del APK (RSA 4096, PKCS12) y pide una contraseña nueva dos veces.
4. Alinea y firma el APK, con los esquemas v2 y v3. Aquí pide la contraseña.
5. Verifica la firma y muestra la huella del certificado.
6. Firma `irontier.json` con ML-DSA-65, y pide su contraseña. Después comprueba el resultado con la clave pública que lleva la app: si no coincide, no deja nada que publicar.

Hace falta **OpenSSL 3.5** o posterior, que viene con Git para Windows. El script lo busca solo.

Resultado, en `dist/`: `irontier-<versión>.apk`, y los tres archivos que se publican: `irontier.apk` (el mismo APK), `irontier.json` (número, tamaño y suma de comprobación) e `irontier.json.sig` (la firma de este último). La carpeta no va a git ni a la carpeta de Gradle, que borra lo que no ha creado él.

## Antes de cada versión

Sube `versionCode` (Android rechaza instalar uno menor) y `versionName` en `app/build.gradle.kts`.

## Guardar las claves

Android solo actualiza una app si la nueva versión lleva la misma firma. Si se pierde el archivo o su contraseña, habrá que desinstalar la app, con sus datos, para instalar otra versión. Si se pierde la clave ML-DSA-65, las apps instaladas dejan de actualizarse solas y la versión siguiente, con una clave nueva, hay que instalarla a mano, sin perder datos. Guarda una copia de los dos archivos en otro dispositivo y las contraseñas en un gestor.

## Instalar

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r --user 0 dist\irontier-0.4.0.apk
```

La build de debug se instala aparte, como `io.github.danix29.irontier.debug`: convive con la firmada y no comparte sus datos.

## Publicar

El QR y el enlace de la app llevan a la **última release de GitHub** y buscan un archivo llamado exactamente `irontier.apk`. Hasta que exista, la página avisa de que aún no está. Publica los tres archivos juntos: sin `irontier.json`, las apps instaladas no se enteran de la versión nueva, y sin `irontier.json.sig` la rechazan.

```powershell
gh release create v0.4.0 dist\irontier.apk dist\irontier.json dist\irontier.json.sig --title "IronTier 0.4.0" --generate-notes
```

## Cómo se actualiza la app

Desde la v0.3.0, la app instalada se actualiza sola. La v0.1.0 no sabe hacerlo: el paso a la v0.3.0 es a mano.

1. **Busca** al abrirse, como mucho cada 12 horas, en `GET /android/version`, que lleva a `irontier.json`. Si falla, no insiste hasta pasados 30 minutos. No hay nada programado en segundo plano ni viaja ningún dato del usuario.
2. **Comprueba** la firma ML-DSA-65 del manifiesto, en `GET /android/signature`. Si no es válida, no descarga nada.
3. **Descarga** el APK a la caché, también con datos móviles (unos 4 MB por versión, con un tope de 10), y comprueba tamaño, SHA-256, que sea esta misma app y su firma. Solo sigue redirecciones al servidor de la app y a GitHub.
4. **Instala** al salir de la app, solo si estaba en una pestaña, sin sesión, sala ni selector de archivos abiertos. Justo antes vuelve a comprobar la firma del manifiesto y la suma del APK guardados. Android exige además la misma firma RSA y un `versionCode` mayor.

La primera vez Android pide permitir la instalación de apps desde IronTier. En Android 8 a 11 pide además confirmar cada versión. Un archivo que Android rechaza no se vuelve a descargar. Si algo sale mal, publica el archivo corregido o una versión con un `versionCode` mayor.

Se apaga en Ajustes, Actualizaciones. Las builds de debug no se actualizan, salvo contra un servidor local (`irontier.apiUrl`).

### La firma ML-DSA-65

- **Qué cubre:** los bytes exactos de `irontier.json`, con el contexto `irontier-release-v1`. Dentro van el `versionCode` y el SHA-256 del APK, así que también quedan firmados.
- **Tamaños:** clave pública, 1.952 B; firma, 3.309 B.
- **Por qué va en un archivo aparte:** en base64 ocupa 4.412 caracteres, y la v0.3.0 rechaza manifiestos de más de 4 KB. Dentro de `irontier.json` habría dejado sin actualizaciones a quien la tiene instalada.
- **Desde cuándo protege:** la v0.3 no conoce esta firma. El paso a la v0.4.0 lo validan solo el SHA-256 y la firma RSA; los siguientes, las dos.
- **Sin clave no hay actualizaciones:** una app compilada sin `release-key.pub.pem` rechaza cualquier versión.
