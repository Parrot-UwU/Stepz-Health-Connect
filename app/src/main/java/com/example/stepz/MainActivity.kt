package com.example.stepz

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.lifecycle.lifecycleScope
import com.example.stepz.ui.theme.StepzTheme
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class MainActivity : ComponentActivity(), SensorEventListener {

    private val TAG = "Stepz"
    private var _healthConnectClient: HealthConnectClient? = null
    private val healthConnectClient: HealthConnectClient
        get() {
            if (_healthConnectClient == null) {
                _healthConnectClient = HealthConnectClient.getOrCreate(this)
            }
            return _healthConnectClient!!
        }

    private lateinit var sensorManager: SensorManager
    private var stepCounterSensor: Sensor? = null
    private var stepDetectorSensor: Sensor? = null

    // States for displaying sensor data
    private var hardwareTotalSteps by mutableStateOf(0f)
    private var detectedStepsCount by mutableStateOf(0)
    private var counterSensorStatus by mutableStateOf("Initializing...")
    private var detectorSensorStatus by mutableStateOf("Initializing...")

    private val permissions = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getWritePermission(StepsRecord::class)
    )

    private val requestPermissionActivityContract = PermissionController.createRequestPermissionResultContract()

    private val requestPermissions = registerForActivityResult(requestPermissionActivityContract) { granted ->
        Log.d(TAG, "Health permissions result: $granted")
        if (granted.containsAll(permissions)) {
            Toast.makeText(this, "Health permissions granted", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Health permissions NOT fully granted", Toast.LENGTH_SHORT).show()
        }
    }

    private val activityRecognitionPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        Log.d(TAG, "Activity recognition permission result: $isGranted")
        if (isGranted) {
            registerSensors()
        } else {
            Toast.makeText(this, "Activity Recognition permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "onCreate called")
        enableEdgeToEdge()

        try {
            sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            stepCounterSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            stepDetectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)

            counterSensorStatus = if (stepCounterSensor != null) "Found" else "Not Found"
            detectorSensorStatus = if (stepDetectorSensor != null) "Found" else "Not Found"

            checkAndRequestActivityRecognitionPermission()
            checkHealthConnectStatus()
        } catch (e: Exception) {
            Log.e(TAG, "Error in onCreate setup", e)
        }

        setContent {
            StepzTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    StepInputScreen(
                        modifier = Modifier.padding(innerPadding),
                        hardwareTotal = hardwareTotalSteps,
                        detectedCount = detectedStepsCount,
                        counterStatus = counterSensorStatus,
                        detectorStatus = detectorSensorStatus,
                        onSaveSteps = { steps -> saveSteps(steps) },
                        onRequestPermissions = { 
                            Log.d(TAG, "Fix Permissions clicked")
                            requestPermissions.launch(permissions) 
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "onResume called")
        if (hasActivityRecognitionPermission()) {
            registerSensors()
        }
    }

    private fun registerSensors() {
        Log.d(TAG, "Registering sensors...")
        try {
            stepCounterSensor?.let {
                val result = sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
                Log.d(TAG, "Step Counter register result: $result")
                if (result) {
                    if (counterSensorStatus != "Active") counterSensorStatus = "Waiting for data..."
                } else {
                    counterSensorStatus = "Register Failed"
                }
            }
            stepDetectorSensor?.let {
                val result = sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
                Log.d(TAG, "Step Detector register result: $result")
                if (result) {
                    if (detectorSensorStatus != "Step Detected!") detectorSensorStatus = "Waiting for data..."
                } else {
                    detectorSensorStatus = "Register Failed"
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error registering sensors", e)
        }
    }

    private fun hasActivityRecognitionPermission(): Boolean {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACTIVITY_RECOGNITION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        Log.d(TAG, "Activity recognition permission granted: $granted")
        return granted
    }

    private fun checkAndRequestActivityRecognitionPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (!hasActivityRecognitionPermission()) {
                Log.d(TAG, "Requesting activity recognition permission")
                activityRecognitionPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        Log.d(TAG, "onPause called")
        try {
            sensorManager.unregisterListener(this)
        } catch (e: Exception) {
            Log.e(TAG, "Error unregistering sensors", e)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        // Log sparingly to avoid flooding
        // Log.d(TAG, "Sensor changed: ${event.sensor.type} value: ${event.values[0]}")
        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                hardwareTotalSteps = event.values[0]
                counterSensorStatus = "Active"
            }
            Sensor.TYPE_STEP_DETECTOR -> {
                if (event.values[0] == 1.0f) {
                    detectedStepsCount++
                    detectorSensorStatus = "Step Detected!"
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun checkHealthConnectStatus() {
        try {
            val availabilityStatus = HealthConnectClient.getSdkStatus(this)
            Log.d(TAG, "Health Connect status: $availabilityStatus")
            if (availabilityStatus == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
                Log.d(TAG, "Health Connect update required, redirecting to Play Store")
                val uriString = "market://details?id=com.google.android.apps.healthdata"
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse(uriString)
                    setPackage("com.android.vending")
                }
                startActivity(intent)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking Health Connect status", e)
        }
    }

    private fun saveSteps(stepCount: Long) {
        Log.d(TAG, "saveSteps called with count: $stepCount")
        lifecycleScope.launch {
            try {
                val availabilityStatus = HealthConnectClient.getSdkStatus(this@MainActivity)
                if (availabilityStatus != HealthConnectClient.SDK_AVAILABLE) {
                    Log.w(TAG, "Health Connect not available for writing: $availabilityStatus")
                    Toast.makeText(this@MainActivity, "Health Connect not available", Toast.LENGTH_LONG).show()
                    return@launch
                }

                val granted = healthConnectClient.permissionController.getGrantedPermissions()
                Log.d(TAG, "Current granted permissions: $granted")
                
                if (granted.containsAll(permissions)) {
                    Log.d(TAG, "All permissions granted, preparing record")
                    val endTime = ZonedDateTime.now().truncatedTo(ChronoUnit.SECONDS)
                    val startTime = endTime.minusMinutes(1)
                    
                    val record = StepsRecord(
                        count = stepCount,
                        startTime = startTime.toInstant(),
                        startZoneOffset = startTime.offset,
                        endTime = endTime.toInstant(),
                        endZoneOffset = endTime.offset,
                        metadata = Metadata.manualEntry()
                    )
                    Log.d(TAG, "Inserting record: $record")
                    healthConnectClient.insertRecords(listOf(record))
                    Log.d(TAG, "Record inserted successfully")
                    Toast.makeText(this@MainActivity, "Steps saved!", Toast.LENGTH_SHORT).show()
                } else {
                    Log.d(TAG, "Permissions not sufficient, requesting permissions")
                    requestPermissions.launch(permissions)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in saveSteps", e)
                Toast.makeText(this@MainActivity, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
fun StepInputScreen(
    modifier: Modifier = Modifier,
    hardwareTotal: Float,
    detectedCount: Int,
    counterStatus: String,
    detectorStatus: String,
    onSaveSteps: (Long) -> Unit,
    onRequestPermissions: () -> Unit
) {
    var stepInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Hardware Sensor Status", style = MaterialTheme.typography.titleMedium)
        Text("Counter: $counterStatus (${hardwareTotal.toInt()} steps)")
        Text("Detector: $detectorStatus ($detectedCount session steps)")
        
        Spacer(modifier = Modifier.height(32.dp))

        OutlinedTextField(
            value = stepInput,
            onValueChange = { 
                // Only allow numbers
                if (it.all { char -> char.isDigit() }) {
                    stepInput = it 
                }
            },
            label = { Text("Manual Step Entry") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                Log.d("Stepz", "Save button clicked")
                val steps = stepInput.toLongOrNull()
                if (steps != null) {
                    onSaveSteps(steps)
                } else {
                    Log.d("Stepz", "Invalid step input: $stepInput")
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
        ) {
            Text("Save to Health Connect")
        }
        
        TextButton(onClick = {
            Log.d("Stepz", "Fix Permissions button clicked")
            onRequestPermissions()
        }) {
            Text("Fix Permissions")
        }
    }
}
