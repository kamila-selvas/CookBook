package com.example.cookbook.data.dto

import com.google.gson.annotations.SerializedName

data class RegisterRequestDto(
    @SerializedName("nombre")
    val nombre: String,

    @SerializedName("correo")
    val correo: String,

    @SerializedName("password")
    val password: String
)

data class RegisterResponseDto(
    @SerializedName("id")
    val id: Int? = null,

    @SerializedName("nombre")
    val nombre: String? = null,

    @SerializedName("correo")
    val correo: String? = null,

    @SerializedName("mensaje")
    val mensaje: String? = null,

    @SerializedName("message")
    val message: String? = null
)

data class LoginRequestDto(
    @SerializedName("correo")
    val correo: String,

    @SerializedName("password")
    val password: String
)

data class LoginUserDto(
    @SerializedName(value = "id", alternate = ["user_id", "usuario_id"])
    val id: Int? = null,

    @SerializedName(value = "nombre", alternate = ["name"])
    val nombre: String? = null,

    @SerializedName(value = "correo", alternate = ["email"])
    val correo: String? = null,

    @SerializedName("role")
    val role: String? = null,

    @SerializedName("rol")
    val rol: String? = null
)

data class LoginResponseDto(
    @SerializedName("access_token")
    val accessToken: String,

    @SerializedName("token_type")
    val tokenType: String = "bearer",

    @SerializedName(value = "user_id", alternate = ["usuario_id", "userId", "id"])
    val userId: Int? = null,

    @SerializedName(value = "nombre", alternate = ["name"])
    val nombre: String? = null,

    @SerializedName(value = "correo", alternate = ["email"])
    val correo: String? = null,

    @SerializedName("role")
    val role: String? = null,

    @SerializedName("rol")
    val rol: String? = null,

    @SerializedName(value = "usuario", alternate = ["user"])
    val usuario: LoginUserDto? = null
)
