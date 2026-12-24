package com.example.accessoriesmanager.viewmodel

/**
 * Firebase entrega sus errores en inglés. Aquí se traducen los que el usuario puede resolver, a
 * partir del código de `FirebaseAuthException.errorCode`; null = no hay un mensaje específico.
 *
 * Correo inexistente y contraseña equivocada dicen lo mismo a propósito: así la pantalla no le
 * confirma a un extraño qué correos tienen cuenta.
 */
internal fun authErrorMessage(errorCode: String?): String? = when (errorCode) {
    "ERROR_INVALID_EMAIL" -> "El correo no es válido"
    "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND", "ERROR_INVALID_CREDENTIAL" ->
        "El correo o la contraseña no son correctos"
    "ERROR_EMAIL_ALREADY_IN_USE" -> "Ya existe una cuenta con ese correo"
    "ERROR_WEAK_PASSWORD" -> "La contraseña debe tener al menos 6 caracteres"
    "ERROR_USER_DISABLED" -> "Esta cuenta está deshabilitada"
    else -> null
}
