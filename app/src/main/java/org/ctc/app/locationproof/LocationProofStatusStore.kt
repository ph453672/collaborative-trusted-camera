package org.ctc.app.locationproof

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData

class LocationProofStatusStore {
    private val _status = MutableLiveData<LocationProofStatus>().apply {
        value = LocationProofStatus(verifiedUntil = null)
    }
    val status: LiveData<LocationProofStatus> get() = _status

    fun updateStatus(newStatus: LocationProofStatus) {
        _status.postValue(newStatus)
    }

    fun reset() = updateStatus(LocationProofStatus(verifiedUntil = null))
}