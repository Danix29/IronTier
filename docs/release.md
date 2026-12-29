# Publicar una versión

La app se distribuye como APK firmado, sin tienda. La clave de firma vive **fuera del repositorio**, en `~/.irontier/irontier-release.jks`, y su contraseña solo se escribe en la terminal: ni Gradle, ni la CI, ni ningún archivo la guardan.

```powershell
.\scripts\release.ps1
```

1. Compila la release con R8 y comprueba permisos y dependencias (`verifyNetworkHygiene`).
2. La primera vez, crea la clave (RSA 4096, PKCS12) y pide una contraseña nueva dos veces.
3. Alinea y firma el APK, con los esquemas v2 y v3. Aquí pide la contraseña.
4. Verifica la firma y muestra la huella del certificado.

Resultado, en `dist/`: `irontier-<versión>.apk`, y los dos archivos que se publican, `irontier.apk` (el mismo APK) e `irontier.json` (número, tamaño y suma de comprobación). La carpeta no va a git ni a la carpeta de Gradle, que borra lo que no ha creado él.

## Antes de cada versión

Sube `versionCode` (Android rechaza instalar uno menor) y `versionName` en `app/build.gradle.kts`.

## Guardar la clave

Android solo actualiza una app si la nueva versión lleva la misma firma. Si se pierde el archivo o su contraseña, habrá que desinstalar la app, con sus datos, para instalar otra versión. Guarda una copia del `.jks` en otro dispositivo y la contraseña en un gestor.

## Instalar

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r --user 0 dist\irontier-0.3.1.apk
```

La build de debug se instala aparte, como `io.github.danix29.irontier.debug`: convive con la firmada y no comparte sus datos.

## Publicar

El QR y el enlace de la app llevan a la **última release de GitHub** y buscan un archivo llamado exactamente `irontier.apk`. Hasta que exista, la página avisa de que aún no está. Publica los dos archivos juntos: sin `irontier.json`, las apps instaladas no se enteran de la versión nueva.

```powershell
gh release create v0.3.1 dist\irontier.apk dist\irontier.json --title "IronTier 0.3.1" --generate-notes
```

## Cómo se actualiza la app

Desde la v0.3.0, la app instalada se actualiza sola. La v0.1.0 no sabe hacerlo: el paso a la v0.3.0 es a mano.

1. **Busca** al abrirse, como mucho cada 12 horas, en `GET /android/version`, que lleva a `irontier.json`. Si falla, no insiste hasta pasados 30 minutos. No hay nada programado en segundo plano ni viaja ningún dato del usuario.
2. **Descarga** el APK a la caché, también con datos móviles (unos 4 MB por versión, con un tope de 10), y comprueba tamaño, SHA-256, que sea esta misma app y su firma. Solo sigue redirecciones al servidor de la app y a GitHub.
3. **Instala** al salir de la app, solo si estaba en una pestaña, sin sesión, sala ni selector de archivos abiertos. Android exige la misma firma y un `versionCode` mayor.

La primera vez Android pide permitir la instalación de apps desde IronTier. En Android 8 a 11 pide además confirmar cada versión. Un archivo que Android rechaza no se vuelve a descargar. Si algo sale mal, publica el archivo corregido o una versión con un `versionCode` mayor.

Se apaga en Ajustes, Actualizaciones. Las builds de debug no se actualizan, salvo contra un servidor local (`irontier.apiUrl`).
