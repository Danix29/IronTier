# Publicar una versión

La app se distribuye como APK firmado, sin tienda. La clave de firma vive **fuera del repositorio**, en `~/.irontier/irontier-release.jks`, y su contraseña solo se escribe en la terminal: ni Gradle, ni la CI, ni ningún archivo la guardan.

```powershell
.\scripts\release.ps1
```

1. Compila la release con R8 y comprueba permisos y dependencias (`verifyNetworkHygiene`).
2. La primera vez, crea la clave (RSA 4096, PKCS12) y pide una contraseña nueva dos veces.
3. Alinea y firma el APK, con los esquemas v2 y v3. Aquí pide la contraseña.
4. Verifica la firma y muestra la huella del certificado.

Resultado: `dist/irontier-<versión>.apk`. No va a git ni a la carpeta de Gradle, que borra lo que no ha creado él.

## Antes de cada versión

Sube `versionCode` (Android rechaza instalar uno menor) y `versionName` en `app/build.gradle.kts`.

## Guardar la clave

Android solo actualiza una app si la nueva versión lleva la misma firma. Si se pierde el archivo o su contraseña, habrá que desinstalar la app, con sus datos, para instalar otra versión. Guarda una copia del `.jks` en otro dispositivo y la contraseña en un gestor.

## Instalar

```powershell
adb install -r dist\irontier-0.2.0.apk
```

La build de debug se instala aparte, como `io.github.danix29.irontier.debug`: convive con la firmada y no comparte sus datos.

## Publicar

El QR y el enlace de la app llevan a la **última release de GitHub** y buscan un archivo llamado exactamente `irontier.apk`. Hasta que exista, la página avisa de que aún no está.

```powershell
Copy-Item dist\irontier-0.2.0.apk dist\irontier.apk
gh release create v0.2.0 dist\irontier.apk --title "IronTier 0.2.0" --generate-notes
```
