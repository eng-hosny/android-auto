package com.hosny.callrouter

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.OutcomeReceiver
import android.telecom.Call
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import androidx.car.app.connection.CarConnection
import androidx.lifecycle.Observer

fun Context.prefs() = getSharedPreferences("cfg", Context.MODE_PRIVATE)

class RouteService : InCallService() {
    private val handler = Handler(Looper.getMainLooper())
    private var endpoints: List<CallEndpoint> = emptyList()
    private var current: CallEndpoint? = null
    private var inCar = false
    private var scheduled = false
    private val car by lazy { CarConnection(applicationContext).type }
    private val carObserver = Observer<Int> { inCar = it == CarConnection.CONNECTION_TYPE_PROJECTION }

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = check(call)
    }

    override fun onCreate() {
        super.onCreate()
        car.observeForever(carObserver)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        car.removeObserver(carObserver)
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        call.registerCallback(callback)
        check(call)
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        if (calls.isEmpty()) {
            scheduled = false
            handler.removeCallbacksAndMessages(null)
        }
    }

    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        endpoints = availableEndpoints
    }

    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        current = callEndpoint
    }

    // Route only at the start of a call, so a later manual choice is respected
    private fun check(call: Call) {
        val state = call.details.state
        if (state != Call.STATE_DIALING && state != Call.STATE_ACTIVE) return
        if (call.details.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)) return
        if (scheduled) return
        scheduled = true
        for (delay in longArrayOf(300, 1500, 3500)) handler.postDelayed({ route() }, delay)
    }

    private fun route() {
        val p = prefs()
        if (!p.getBoolean("enabled", true)) return
        if (p.getBoolean("carOnly", true) && !inCar) return
        val earpiece = endpoints.find { it.endpointType == CallEndpoint.TYPE_EARPIECE }
        val target = when (p.getString("output", "buds")) {
            "speaker" -> endpoints.find { it.endpointType == CallEndpoint.TYPE_SPEAKER }
            "earpiece" -> earpiece
            else -> endpoints.find {
                it.endpointType == CallEndpoint.TYPE_BLUETOOTH &&
                    it.endpointName.toString() == p.getString("device", "")
            } ?: earpiece
        } ?: return report("الجهاز المطلوب غير متاح")
        if (current?.identifier == target.identifier) return report("الصوت على ${target.endpointName}")
        requestCallEndpointChange(target, mainExecutor,
            object : OutcomeReceiver<Void, CallEndpointException> {
                override fun onResult(result: Void?) = report("اتحولت على ${target.endpointName}")
                override fun onError(error: CallEndpointException) = report("فشل التحويل: ${error.code}")
            })
    }

    private fun report(text: String) {
        prefs().edit().putString("last", text).apply()
    }
}
