package com.ns1.signalfx.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "signals")
data class Signal(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    // Common fields
    val itemType: String, // "SIGNAL" or "MESSAGE"
    val timestamp: String, // ISO 8601 format, was openTimestamp

    // Message-specific fields
    val message: String? = null,

    // Signal-specific fields
    val signalId: String? = null, // Unique ID from the server
    val asset: String? = null,
    val action: String? = null,
    val entryPrice: String? = null,
    val takeProfit: String? = null,
    val stopLoss: String? = null,
    var result: String? = null, // GAIN, LOSS
    var profitPips: String? = null,
    var profitUsd: String? = null,
    var closeTimestamp: String? = null // ISO 8601 format
)
