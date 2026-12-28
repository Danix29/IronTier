package io.github.danix29.irontier.web

/** What only the web app says. Everything else comes from the texts of the app. */
internal object WebTexts {
    const val PRIVACY = "Se guardan en este dispositivo y no se envían a ningún sitio."
    const val INSTALL_TITLE = "Instala IronTier"
    const val INSTALL_WHY = "Así se abre a pantalla completa y funciona sin conexión. Además, Safari borra los datos de las webs que no usas durante unos días, y los de una app instalada no."
    val INSTALL_STEPS = listOf(
        "Toca el botón Compartir de Safari.",
        "Elige «Añadir a pantalla de inicio».",
        "Abre IronTier desde su icono y rellena ahí tu perfil: lo que apuntes en Safari no pasa a la app instalada.",
    )
    const val INSTALL_SKIP = "Seguir en el navegador"
    const val ELSEWHERE = "IronTier está abierta en otra pestaña. Ciérrala para seguir aquí."
    const val NOT_SAVED = "No se han podido guardar los últimos cambios. Libera espacio en el dispositivo."
    const val BROKEN_TITLE = "No se pueden leer tus datos"
    const val BROKEN_TEXT = "Siguen guardados en este dispositivo. Descárgalos antes de empezar de cero, por si se pueden recuperar."
    const val BROKEN_NEWER = "Los guardó una versión más nueva de IronTier. Cierra la app del todo y vuelve a abrirla para actualizarla."
    const val BROKEN_EXPORT = "Descargar mis datos"
    const val BROKEN_RESET = "Empezar de cero"
    const val BROKEN_RESET_TITLE = "¿Borrar tus datos?"
    const val BROKEN_RESET_TEXT = "Se borra todo lo que hay guardado en este dispositivo. No se puede deshacer."
    const val STORAGE_BLOCKED = "El navegador no deja guardar datos. Si estás en una ventana privada, abre IronTier en una normal."
    const val SHARE_DETAIL = "Con un enlace para Android y iPhone"
    const val LINK_COPIED = "Enlace copiado"
    const val ONLY_ANDROID = "Los check-ins con foto, el círculo de amigos y crear ejercicios propios solo están en la app de Android. Puedes pasar tus datos de una a otra con una copia de seguridad."
    const val REST_DETAIL = "Suena solo con IronTier en pantalla, que se mantiene encendida mientras descansas."
}
