package com.example.imcarduino

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.os.Build
import android.os.Bundle
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import android.util.Patterns
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.*
import java.util.*

class MainActivity : AppCompatActivity() {

    // Firebase
    private lateinit var registrosRef: DatabaseReference

    // Nuevos campos
    private lateinit var txtNombre: EditText
    private lateinit var txtTelefono: EditText
    private lateinit var txtCorreo: EditText

    private lateinit var txtEdad: EditText
    private lateinit var txtPeso: EditText
    private lateinit var txtEstatura: EditText
    private lateinit var rgSexo: RadioGroup
    private lateinit var btnCalcular: Button
    private lateinit var txtResultado: TextView
    private lateinit var btnConectar: Button
    private lateinit var btnEnviar: Button

    private var btOut: java.io.OutputStream? = null
    private var btIn: java.io.InputStream? = null

    private val sppUUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Firebase Reference
        registrosRef = FirebaseDatabase.getInstance().getReference("registros")

        // Bind views (incluyendo los nuevos)
        txtNombre = findViewById(R.id.txtNombre)
        txtTelefono = findViewById(R.id.txtTelefono)
        txtCorreo = findViewById(R.id.txtCorreo)

        txtEdad = findViewById(R.id.txtEdad)
        txtPeso = findViewById(R.id.txtPeso)
        txtEstatura = findViewById(R.id.txtEstatura)
        rgSexo = findViewById(R.id.rgSexo)
        btnCalcular = findViewById(R.id.btnCalcular)
        txtResultado = findViewById(R.id.txtResultado)
        btnConectar = findViewById(R.id.btnConectar)
        btnEnviar = findViewById(R.id.btnEnviar)

        btnCalcular.setOnClickListener {
            // Validar TODOS los campos antes de calcular
            if (!validarCampos()) {
                return@setOnClickListener
            }

            val (imc, estado, codigo) = calcularYClasificar()
            txtResultado.text = "IMC: %.2f\nEstado: %s\nCódigo a enviar: %s"
                .format(Locale.US, imc, estado, codigo)

            // Guardar en Firebase también
            guardarRegistro(imc, estado)
        }

        btnConectar.setOnClickListener { onClickConectar() }
        btnEnviar.setOnClickListener {
            val (_, _, codigo) = calcularYClasificar()
            sendChar(codigo)
        }
    }

    /**
     * Valida:
     * - Nombre: solo letras y espacios, mínimo 3 caracteres
     * - Teléfono: exactamente 10 dígitos
     * - Correo: formato email válido
     * - Edad: 1 a 120
     * - Peso y estatura: > 0
     * - Sexo seleccionado
     */
    private fun validarCampos(): Boolean {
        var valido = true

        val nombre = txtNombre.text.toString().trim()
        val telefono = txtTelefono.text.toString().trim()
        val correo = txtCorreo.text.toString().trim()
        val edadStr = txtEdad.text.toString().trim()
        val pesoStr = txtPeso.text.toString().trim()
        val estaturaStr = txtEstatura.text.toString().trim()

        // Nombre
        if (nombre.length < 3 || !nombre.matches(Regex("^[A-Za-zÁÉÍÓÚáéíóúñÑ ]+$"))) {
            txtNombre.error = "Ingresa un nombre válido"
            valido = false
        } else {
            txtNombre.error = null
        }

        // Teléfono (10 dígitos)
        if (!telefono.matches(Regex("^[0-9]{10}$"))) {
            txtTelefono.error = "Teléfono de 10 dígitos"
            valido = false
        } else {
            txtTelefono.error = null
        }

        // Correo
        if (!Patterns.EMAIL_ADDRESS.matcher(correo).matches()) {
            txtCorreo.error = "Correo electrónico no válido"
            valido = false
        } else {
            txtCorreo.error = null
        }

        // Edad
        val edad = edadStr.toIntOrNull()
        if (edad == null || edad !in 1..120) {
            txtEdad.error = "Edad entre 1 y 120"
            valido = false
        } else {
            txtEdad.error = null
        }

        // Peso
        val peso = pesoStr.toDoubleOrNull()
        if (peso == null || peso <= 0) {
            txtPeso.error = "Peso debe ser mayor a 0"
            valido = false
        } else {
            txtPeso.error = null
        }

        // Estatura (en cm)
        val estatura = estaturaStr.toDoubleOrNull()
        if (estatura == null || estatura <= 0) {
            txtEstatura.error = "Estatura debe ser mayor a 0"
            valido = false
        } else {
            txtEstatura.error = null
        }

        // Sexo
        if (rgSexo.checkedRadioButtonId == -1) {
            toast("Selecciona el sexo")
            valido = false
        }

        if (!valido) {
            toast("Revisa los campos marcados")
        }

        return valido
    }

    private fun calcularYClasificar(): Triple<Double, String, Char> {
        val peso = txtPeso.text.toString().toDoubleOrNull() ?: 0.0
        val estaturaCm = txtEstatura.text.toString().toDoubleOrNull() ?: 0.0
        val estaturaM = estaturaCm / 100.0
        val imc = if (peso > 0 && estaturaM > 0) peso / (estaturaM * estaturaM) else 0.0

        val estado: String
        val codigo: Char

        when {
            imc < 18.5 -> {
                estado = "Desnutrición (bajo peso)"
                codigo = 'A'
            }
            imc < 25.0 -> {
                estado = "Normal"
                codigo = 'N'
            }
            else -> {
                estado = "Sobrepeso/Obesidad"
                codigo = 'S'
            }
        }

        return Triple(imc, estado, codigo)
    }

    // ======================= Firebase Save Function =========================

    private fun guardarRegistro(imc: Double, estado: String) {
        val nombre = txtNombre.text.toString().trim()
        val telefono = txtTelefono.text.toString().trim()
        val correo = txtCorreo.text.toString().trim()

        val edad = txtEdad.text.toString().trim().toInt()
        val peso = txtPeso.text.toString().trim().toDouble()
        val estatura = txtEstatura.text.toString().trim().toDouble()

        val sexoId = rgSexo.checkedRadioButtonId
        val sexo = when (sexoId) {
            R.id.rbMasculino -> "Masculino"
            R.id.rbFemenino -> "Femenino"
            else -> "No especificado"
        }

        val id = registrosRef.push().key ?: return
        val timestamp = System.currentTimeMillis()

        val record = HealthRecord(
            id = id,
            timestamp = timestamp,
            edad = edad,
            peso = peso,
            estatura = estatura,
            imc = imc,
            sexo = sexo,
            estado = estado,
            nombre = nombre,
            telefono = telefono,
            correo = correo
        )

        registrosRef.child(id).setValue(record)
            .addOnSuccessListener {
                toast("Registro guardado en Firebase")
            }
            .addOnFailureListener {
                toast("Error guardando en Firebase: ${it.message}")
            }
    }

    // ========================================================================
    // ============================= Bluetooth Code ===========================
    // ========================================================================

    private fun hasBtScan() =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_SCAN
                ) == PackageManager.PERMISSION_GRANTED

    private fun hasBtConnect() =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED

    private val requestBtPerms = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    private fun ensureBtPerms(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !(hasBtScan() && hasBtConnect())) {
            requestBtPerms.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT
                )
            )
            return false
        }
        return true
    }

    fun onClickConectar() {
        if (!ensureBtPerms()) return
        showBondedPicker()
    }

    @SuppressLint("MissingPermission")
    private fun showBondedPicker() {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null || !adapter.isEnabled) {
            toast("Activa Bluetooth")
            return
        }
        val bonded = adapter.bondedDevices
        if (bonded.isNullOrEmpty()) {
            toast("Empareja el HC-05/HC-06 en Ajustes")
            return
        }
        val list = bonded.toList()
        val labels = list.map { "${it.name ?: "Desconocido"} (${it.address})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Elegir dispositivo emparejado")
            .setItems(labels) { dlg, idx ->
                dlg.dismiss()
                connectToDevice(list[idx])
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    @SuppressLint("MissingPermission")
    private fun connectToDevice(device: BluetoothDevice) {
        if (!ensureBtPerms()) return
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: run {
            toast("No hay adaptador BT")
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (adapter.isDiscovering) adapter.cancelDiscovery()
                val socket = device.createRfcommSocketToServiceRecord(sppUUID)
                socket.connect()
                btOut = socket.outputStream
                btIn = socket.inputStream
                withContext(Dispatchers.Main) {
                    toast("Conectado a ${device.name ?: device.address}")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    toast("No se pudo conectar: ${e.message}")
                }
            }
        }
    }

    private fun sendChar(c: Char) {
        try {
            btOut?.write(byteArrayOf(c.code.toByte()))
            btOut?.flush()
            toast("Enviado: $c")
        } catch (e: Exception) {
            toast("Error enviando: ${e.message}")
        }
    }

    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
