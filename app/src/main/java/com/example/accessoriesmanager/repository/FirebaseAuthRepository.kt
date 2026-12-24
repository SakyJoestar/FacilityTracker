package com.example.accessoriesmanager.repository

import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

class FirebaseAuthRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : AuthRepository {

    override suspend fun login(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    override suspend fun register(name: String, email: String, password: String) {
        auth.createUserWithEmailAndPassword(email, password).await()

        val user = auth.currentUser ?: error("No se pudo obtener el usuario actual")
        val uid = user.uid

        val userData = hashMapOf(
            "name" to name,
            "email" to email,
            "createdAt" to FieldValue.serverTimestamp()
        )

        saveProfile(firestore.collection("users").document(uid).set(userData))
    }

    override suspend fun loginWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential).await()

        val user = auth.currentUser ?: error("Usuario de Firebase nulo")
        val uid = user.uid

        val userData = hashMapOf(
            "name" to (user.displayName ?: ""),
            "email" to (user.email ?: ""),
            "photoUrl" to (user.photoUrl?.toString()),
            "lastLogin" to FieldValue.serverTimestamp()
        )

        saveProfile(firestore.collection("users").document(uid).set(userData, SetOptions.merge()))
    }

    override suspend fun sendPasswordReset(email: String) {
        auth.setLanguageCode("es") // el correo lo redacta Firebase: sin esto llega en inglés
        auth.sendPasswordResetEmail(email).await()
    }

    /**
     * Espera el guardado del perfil, pero con límite: sin red, Firestore no falla sino que espera
     * indefinidamente. En ese punto la sesión ya está iniciada y Firestore deja la escritura en su
     * propia cola para enviarla al volver la conexión, así que es seguro continuar.
     */
    private suspend fun saveProfile(write: Task<Void>) {
        withTimeoutOrNull(PROFILE_WRITE_TIMEOUT_MS) { write.await() }
    }

    private companion object {
        const val PROFILE_WRITE_TIMEOUT_MS = 10_000L
    }
}
