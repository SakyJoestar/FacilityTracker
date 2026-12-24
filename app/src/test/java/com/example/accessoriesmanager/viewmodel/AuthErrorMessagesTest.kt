package com.example.accessoriesmanager.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthErrorMessagesTest {

    @Test
    fun `correo inexistente y contrasena equivocada dan el mismo mensaje`() {
        val wrongPassword = authErrorMessage("ERROR_WRONG_PASSWORD")
        assertEquals("El correo o la contraseña no son correctos", wrongPassword)
        assertEquals(wrongPassword, authErrorMessage("ERROR_USER_NOT_FOUND"))
        assertEquals(wrongPassword, authErrorMessage("ERROR_INVALID_CREDENTIAL"))
    }

    @Test
    fun `correo ya registrado explica el problema`() {
        assertEquals("Ya existe una cuenta con ese correo", authErrorMessage("ERROR_EMAIL_ALREADY_IN_USE"))
    }

    @Test
    fun `un codigo desconocido o ausente no tiene mensaje propio`() {
        assertNull(authErrorMessage("ERROR_ALGO_NUEVO"))
        assertNull(authErrorMessage(null))
    }
}
