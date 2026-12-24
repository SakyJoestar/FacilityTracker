package com.example.accessoriesmanager.view.fragment

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.accessoriesmanager.R
import com.example.accessoriesmanager.databinding.FragmentLoginBinding
import com.example.accessoriesmanager.model.AuthStatus
import com.example.accessoriesmanager.ui.showSnack
import com.example.accessoriesmanager.viewmodel.AuthViewModel
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest
import androidx.core.content.edit

@AndroidEntryPoint
class LoginFragment : Fragment() {

    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!

    // ✅ MVVM
    private val authViewModel: AuthViewModel by viewModels()

    // 🔹 Google Sign-In (UI)
    private lateinit var googleSignInClient: GoogleSignInClient

    companion object {
        private const val TAG = "LoginFragment"
    }

    private val googleSignInLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            // Google entrega el motivo del fallo dentro de `data`, aunque resultCode no sea OK
            val data = result.data
            if (data == null) {
                showGoogleCancelled()
                return@registerForActivityResult
            }

            try {
                val idToken = GoogleSignIn.getSignedInAccountFromIntent(data)
                    .getResult(ApiException::class.java)
                    .idToken

                if (idToken != null) {
                    // ✅ Se lo pasamos al ViewModel
                    authViewModel.loginWithGoogleToken(idToken)
                } else {
                    Toast.makeText(requireContext(), getString(R.string.token_de_google_invalido), Toast.LENGTH_SHORT).show()
                }
            } catch (e: ApiException) {
                Log.w(TAG, "Google sign in failed", e)
                if (e.statusCode == GoogleSignInStatusCodes.SIGN_IN_CANCELLED) showGoogleCancelled()
                else authViewModel.onGoogleSignInFailed(
                    isNetworkError = e.statusCode == CommonStatusCodes.NETWORK_ERROR
                )
            }
        }

    private fun showGoogleCancelled() {
        Toast.makeText(requireContext(), getString(R.string.inicio_con_google_cancelado), Toast.LENGTH_SHORT).show()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        // 1) Aplicar tema guardado ANTES de inflar la vista (lo dejamos aquí como pediste)
        val prefs = requireContext().getSharedPreferences("settings", Context.MODE_PRIVATE)
        val isDark = prefs.getBoolean("dark_mode", false)

        AppCompatDelegate.setDefaultNightMode(
            if (isDark) AppCompatDelegate.MODE_NIGHT_YES
            else AppCompatDelegate.MODE_NIGHT_NO
        )

        // 2) Inflar layout
        _binding = FragmentLoginBinding.inflate(inflater, container, false)

        // 3) Configurar switch tema
        switchDarkMode()

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Google client
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()

        googleSignInClient = GoogleSignIn.getClient(requireActivity(), gso)

        customizeGoogleButton()
        switchDarkMode()
        setupAuthTabs()
        setupListeners()
        observeAuthState()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    /* ------------ OBSERVER MVVM ------------ */

    private fun observeAuthState() {
        viewLifecycleOwner.lifecycleScope.launchWhenStarted {
            authViewModel.status.collectLatest { status ->
                setLoading(status is AuthStatus.Loading)

                when (status) {
                    is AuthStatus.Idle, is AuthStatus.Loading -> Unit

                    is AuthStatus.Success -> {
                        Toast.makeText(requireContext(), status.message, Toast.LENGTH_SHORT).show()
                        navigateToHome()
                        authViewModel.resetStatus()
                    }

                    is AuthStatus.Info -> {
                        hideKeyboard()
                        showSnack(status.message, Snackbar.LENGTH_LONG)
                        authViewModel.resetStatus()
                    }

                    is AuthStatus.Error -> {
                        hideKeyboard() // si no, taparía el Snackbar
                        showSnack(status.message, Snackbar.LENGTH_LONG)
                        // StateFlow no reemite un valor igual: sin volver a Idle, repetir el mismo
                        // error (ej. seguir sin internet) no mostraría nada la segunda vez.
                        authViewModel.resetStatus()
                    }
                }
            }
        }
    }

    /** Evita toques repetidos y deja ver que el intento está en curso. */
    private fun setLoading(loading: Boolean) {
        binding.loginButton.isEnabled = !loading
        binding.signupButton.isEnabled = !loading
        binding.googleSignInButtonId.isEnabled = !loading
        binding.loginButton.setText(if (loading) R.string.iniciando_sesion else R.string.iniciar_sesion)
        binding.signupButton.setText(if (loading) R.string.registrando else R.string.registrarse)
    }

    private fun hideKeyboard() {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(binding.root.windowToken, 0)
    }

    /* ------------ MODO OSCURO (SE QUEDA EN FRAGMENT) ------------ */

    private fun enableDarkMode() {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
    }

    private fun disableDarkMode() {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
    }

    private fun switchDarkMode() {
        val swMode = binding.switchCompat

        val prefs = requireContext().getSharedPreferences("settings", Context.MODE_PRIVATE)
        val isDarkSaved = prefs.getBoolean("dark_mode", false)

        if (isDarkSaved) enableDarkMode() else disableDarkMode()

        swMode.isChecked = isDarkSaved

        swMode.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit { putBoolean("dark_mode", isChecked) }
            if (isChecked) enableDarkMode() else disableDarkMode()
        }
    }

    /* ------------ TABS LOGIN / SIGNUP ------------ */

    private fun setupAuthTabs() {
        binding.authToggleGroup.check(binding.loginTabButton.id)
        updateGoogleTexts(isLogin = true)

        binding.authToggleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener

            when (checkedId) {
                binding.loginTabButton.id -> {
                    binding.loginForm.visibility = View.VISIBLE
                    binding.signupForm.visibility = View.GONE
                    updateGoogleTexts(isLogin = true)
                }

                binding.signupTabButton.id -> {
                    binding.loginForm.visibility = View.GONE
                    binding.signupForm.visibility = View.VISIBLE
                    updateGoogleTexts(isLogin = false)
                }
            }
        }
    }

    private fun updateGoogleTexts(isLogin: Boolean) {
        val btnText = if (isLogin) getString(R.string.google_login) else getString(R.string.google_signup)
        val tvText = if (isLogin) getString(R.string.or_login_email) else getString(R.string.or_signup_email)

        binding.orEmailTextView.text = tvText

        for (i in 0 until binding.googleSignInButtonId.childCount) {
            val child = binding.googleSignInButtonId.getChildAt(i)
            if (child is android.widget.TextView) {
                child.text = btnText
                child.textSize = 14f
            }
        }
    }

    private fun customizeGoogleButton() {
        for (i in 0 until binding.googleSignInButtonId.childCount) {
            val child = binding.googleSignInButtonId.getChildAt(i)
            if (child is android.widget.TextView) {
                child.textSize = 14f
                child.isAllCaps = false
            }
        }
    }

    /* ------------ LISTENERS (LLAMAN AL VIEWMODEL) ------------ */

    private fun signInWithGoogle() {
        if (!authViewModel.checkConnection()) return
        googleSignInClient.signOut().addOnCompleteListener {
            googleSignInLauncher.launch(googleSignInClient.signInIntent)
        }
    }

    private fun setupListeners() {

        binding.googleSignInButtonId.setOnClickListener {
            signInWithGoogle()
        }

        binding.loginButton.setOnClickListener {
            val email = binding.emailEditText.text?.toString()?.trim().orEmpty()
            val password = binding.passwordEditText.text?.toString()?.trim().orEmpty()

            if (email.isBlank() || password.isBlank()) {
                Toast.makeText(requireContext(), getString(R.string.ingresa_correo_y_contrasena), Toast.LENGTH_SHORT).show()
            } else {
                authViewModel.login(email, password)
            }
        }

        binding.forgotPasswordTextView.setOnClickListener {
            val email = binding.emailEditText.text?.toString()?.trim().orEmpty()
            if (Patterns.EMAIL_ADDRESS.matcher(email).matches()) confirmPasswordReset(email)
            else {
                hideKeyboard()
                showSnack(getString(R.string.escribe_tu_correo_para_recuperar), Snackbar.LENGTH_LONG)
            }
        }

        binding.signupButton.setOnClickListener {
            val name = binding.nameEditText.text?.toString()?.trim().orEmpty()
            val email = binding.signupEmailEditText.text?.toString()?.trim().orEmpty()
            val password = binding.signupPasswordEditText.text?.toString()?.trim().orEmpty()
            val confirm = binding.confirmPasswordEditText.text?.toString()?.trim().orEmpty()

            if (name.isBlank() || email.isBlank() || password.isBlank() || confirm.isBlank()) {
                Toast.makeText(requireContext(), getString(R.string.completa_todos_los_campos), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (password.length < 6) {
                Toast.makeText(requireContext(), getString(R.string.la_contrasena_debe_tener_al_menos), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (password != confirm) {
                Toast.makeText(requireContext(), getString(R.string.las_contrasenas_no_coinciden), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            authViewModel.register(name, email, password)
        }
    }

    /** Se muestra el correo antes de enviar, por si quedó mal escrito. */
    private fun confirmPasswordReset(email: String) {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.recuperar_contrasena))
            .setMessage(getString(R.string.recuperar_contrasena_mensaje, email))
            .setPositiveButton(getString(R.string.enviar)) { _, _ -> authViewModel.sendPasswordReset(email) }
            .setNegativeButton(getString(R.string.cancelar), null)
            .show()
    }

    /* ------------ NAVIGATION ------------ */

    private fun navigateToHome() {
        val navOptions = NavOptions.Builder()
            .setPopUpTo(R.id.loginFragment, true)
            .build()

        // ✅ Ajusta aquí tu destino real
        findNavController().navigate(
            R.id.action_loginFragment_to_installationsFragment,
            null,
            navOptions
        )
    }
}
