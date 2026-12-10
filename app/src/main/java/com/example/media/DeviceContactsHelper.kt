package com.example.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DevicePhoneContact(
  val id: String,
  val displayName: String,
  val phoneNumber: String,
  val normalizedPhone: String,
  val hasWhatsApp: Boolean,
)

class DeviceContactsHelper(private val context: Context) {

  suspend fun loadDeviceContacts(): List<DevicePhoneContact> =
    withContext(Dispatchers.IO) {
      val whatsAppContactIds = mutableSetOf<Long>()
      try {
        context.contentResolver.query(
          ContactsContract.Data.CONTENT_URI,
          arrayOf(ContactsContract.Data.CONTACT_ID),
          "${ContactsContract.Data.MIMETYPE} = ?",
          arrayOf("vnd.android.cursor.item/vnd.com.whatsapp.profile"),
          null,
        )?.use { cursor ->
          val idCol = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
          while (cursor.moveToNext()) {
            if (idCol >= 0) {
              whatsAppContactIds.add(cursor.getLong(idCol))
            }
          }
        }
      } catch (_: Exception) {
      }

      val results = linkedMapOf<String, DevicePhoneContact>()
      try {
        context.contentResolver.query(
          ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
          arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
          ),
          null,
          null,
          "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
        )?.use { cursor ->
          val contactIdCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
          val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
          val numCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
          while (cursor.moveToNext()) {
            val contactId = if (contactIdCol >= 0) cursor.getLong(contactIdCol) else -1L
            val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty().trim() else ""
            val rawNumber = if (numCol >= 0) cursor.getString(numCol).orEmpty().trim() else ""
            val normalized = normalizePhoneNumber(rawNumber)
            if (normalized.isBlank()) continue

            val isWa = contactId >= 0 && whatsAppContactIds.contains(contactId)
            val existing = results[normalized]
            if (existing == null || (!existing.hasWhatsApp && isWa)) {
              results[normalized] =
                DevicePhoneContact(
                  id = "dev_${contactId}_$normalized",
                  displayName = name.ifBlank { normalized },
                  phoneNumber = rawNumber.ifBlank { normalized },
                  normalizedPhone = normalized,
                  hasWhatsApp = isWa || (existing?.hasWhatsApp == true),
                )
            }
          }
        }
      } catch (_: Exception) {
      }

      results.values.sortedWith(
        compareByDescending<DevicePhoneContact> { it.hasWhatsApp }
          .thenBy { it.displayName.lowercase() }
      )
    }

  fun readPickedPhoneContact(contactUri: Uri): DevicePhoneContact? {
    return try {
      context.contentResolver.query(
        contactUri,
        arrayOf(
          ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
          ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
          ContactsContract.CommonDataKinds.Phone.NUMBER,
        ),
        null,
        null,
        null,
      )?.use { cursor ->
        if (!cursor.moveToFirst()) return null
        val contactIdCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
        val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val numCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val contactId = if (contactIdCol >= 0) cursor.getLong(contactIdCol) else System.currentTimeMillis()
        val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty().trim() else ""
        val rawNumber = if (numCol >= 0) cursor.getString(numCol).orEmpty().trim() else ""
        val normalized = normalizePhoneNumber(rawNumber)
        if (normalized.isBlank()) return null
        DevicePhoneContact(
          id = "picked_$contactId",
          displayName = name.ifBlank { normalized },
          phoneNumber = rawNumber.ifBlank { normalized },
          normalizedPhone = normalized,
          hasWhatsApp = true,
        )
      }
    } catch (_: Exception) {
      null
    }
  }

  fun openWhatsAppChat(phoneNumber: String, message: String = ""): Result<Unit> {
    val normalized = normalizePhoneNumber(phoneNumber)
    val digits = normalized.removePrefix("+")
    if (digits.length < 7) {
      return Result.failure(
        IllegalArgumentException("Valid WhatsApp phone number is required (e.g. +94771234567).")
      )
    }

    val waUri =
      Uri.parse(
        buildString {
          append("https://wa.me/")
          append(digits)
          if (message.isNotBlank()) {
            append("?text=")
            append(Uri.encode(message))
          }
        }
      )

    val whatsappPackages = listOf("com.whatsapp", "com.whatsapp.w4b")
    for (pkg in whatsappPackages) {
      try {
        val intent =
          Intent(Intent.ACTION_VIEW, waUri).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        if (intent.resolveActivity(context.packageManager) != null) {
          context.startActivity(intent)
          return Result.success(Unit)
        }
      } catch (_: Exception) {
      }
    }

    return try {
      val fallbackIntent =
        Intent(Intent.ACTION_VIEW, waUri).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(fallbackIntent)
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(
        IllegalStateException("Could not open WhatsApp on this device.", e)
      )
    }
  }

  companion object {
    fun normalizePhoneNumber(raw: String): String {
      val digits = raw.replace(Regex("\\D"), "")
      if (digits.isBlank()) return ""
      val cleanDigits =
        when {
          digits.startsWith("00") && digits.length > 9 -> digits.drop(2)
          digits.length == 10 && digits.startsWith("0") -> "94${digits.substring(1)}"
          else -> digits
        }
      if (cleanDigits.length < 7 || cleanDigits.length > 15) return ""
      return "+$cleanDigits"
    }
  }
}
