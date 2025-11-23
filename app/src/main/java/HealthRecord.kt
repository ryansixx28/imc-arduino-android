package com.example.imcarduino

data class HealthRecord(
    var id: String? = null,
    var timestamp: Long? = null,
    var edad: Int? = null,
    var peso: Double? = null,
    var estatura: Double? = null,
    var imc: Double? = null,
    var sexo: String? = null,
    var estado: String? = null,
    var nombre: String? = null,
    var telefono: String? = null,
    var correo: String? = null
)