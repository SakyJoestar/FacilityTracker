package com.example.accessoriesmanager.repository

interface AuthRepository {
    suspend fun login(email: String, password: String)
    suspend fun register(name: String, email: String, password: String)
    suspend fun loginWithGoogle(idToken: String)

    /** Pide a Firebase que envíe a [email] un enlace para crear una contraseña nueva. */
    suspend fun sendPasswordReset(email: String)
}