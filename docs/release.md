# Publicar una versión

La app se distribuye como APK firmado, sin tienda. La clave de firma vive **fuera del repositorio**, en `~/.irontier/irontier-release.jks`, y su contraseña solo se escribe en la terminal: ni Gradle, ni la CI, ni ningún archivo la guardan.

```powershell
.\scripts\release.ps1
```

1. Compila la release con R8 y comprueba permisos y dependencias (`verifyNetworkHygiene`).
2. La primera vez, crea la clave (RSA 4096, PKCS12) y pide una contraseña nueva dos veces.
3. Alinea y firma el APK, con los esquemas v2 y v3. Aquí pide la contraseña.
4. Verifica la firma y muestra la huella del certificado.

Resultado: `app/build/outputs/apk/release/irontier-<versión>.apk`.

## Antes de cada versión

Sube `versionCode` (Android rechaza instalar uno menor) y `versionName` en `app/build.gradle.kts`.

## Guardar la clave

Android solo actualiza una app si la nueva versión lleva la misma firma. Si se pierde el archivo o su contraseña, habrá que desinstalar la app, con sus datos, para instalar otra versión. Guarda una copia del `.jks` en otro dispositivo y la contraseña en un gestor.

## Instalar

```powershell
adb install -r app\build\outputs\apk\release\irontier-0.1.0.apk
```

Las builds de debug y de release llevan firmas distintas y el mismo identificador, así que no pueden convivir ni actualizarse entre sí: para cambiar de una a otra hay que desinstalar, y eso borra los datos. Exporta antes una copia desde Ajustes.
