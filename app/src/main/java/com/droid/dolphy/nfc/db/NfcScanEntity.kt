package com.droid.dolphy.nfc.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "nfc_scans")
data class NfcScanEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val scannedAtMillis: Long,
    val uidHex: String,
    val type: String,
    val techListCsv: String,
    val writable: Boolean?,
    val maxSizeBytes: Int?,
    val ndefRecordType: String?,
    val ndefContent: String?,
    val ndefHex: String?,
    val ntagType: String?,
    val isReadOnly: Boolean?,
    val passwordProtectionSupported: Boolean?,
    val passwordProtectionEnabled: Boolean?,
    val analysisVerdict: String,
    val emvDetected: Boolean,
    val emvInfo: String?,
    /** ISO 14443-A ATQA as "0x0004", captured at scan time for card lookup. */
    val atqaHex: String? = null,
    /** ISO 14443-A SAK as "0x08", captured at scan time for card lookup. */
    val sakHex: String? = null,
    /** EMV application IDs from the PPSE response, comma-separated. */
    val aidsCsv: String? = null,
)


