package com.pantrymate

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.pantrymate.viewmodel.AuthState
import com.pantrymate.viewmodel.AuthViewModel

import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    val auth_view_model: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContentView(R.layout.login_layout)

        val email_edt = findViewById<EditText>(R.id.email)
        val password_edt = findViewById<EditText>(R.id.password)
        val login_btn = findViewById<Button>(R.id.login)
        val output_lbl = findViewById<TextView>(R.id.output)
        auth_view_model.logout()

        lifecycleScope.launch {
            launch {
                auth_view_model.error.collect { error ->
                    if (!error.isNullOrEmpty()) {
                        output_lbl.text = error
                    }
                }
            }

            launch {
                auth_view_model.isLoading.collect { loading ->
                    login_btn.isEnabled = !loading

                    if (loading) {
                        output_lbl.text = "Logging in..."
                    }
                }
            }

            launch {
                auth_view_model.authState.collect { state ->
                    when (state) {
                        is AuthState.Authenticated ->
                            output_lbl.text = "Authenticated!"

                        is AuthState.Unauthenticated ->
                            output_lbl.text = "Not authenticated"

                        is AuthState.Initializing ->
                            output_lbl.text = "Checking authentication..."
                    }
                }
            }
        }

        login_btn.setOnClickListener {
            auth_view_model.login(email_edt.text.toString(), password_edt.text.toString())
        }
    }
}