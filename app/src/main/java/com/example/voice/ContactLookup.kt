package com.example.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat

private const val TAG = "ContactLookup"

object ContactLookup {
    private val kinshipAliases = mapOf(
        "அம்மா" to listOf("அம்மா", "amma", "mom", "mother", "mummy"),
        "அம்மாவுக்கு" to listOf("அம்மா", "amma", "mom", "mother", "mummy"),
        "amma" to listOf("amma", "அம்மா", "mom", "mother", "mummy"),
        "mom" to listOf("mom", "mother", "amma", "அம்மா"),
        "அப்பா" to listOf("அப்பா", "appa", "dad", "father", "daddy"),
        "அப்பாவுக்கு" to listOf("அப்பா", "appa", "dad", "father", "daddy"),
        "appa" to listOf("appa", "அப்பா", "dad", "father", "daddy"),
        "dad" to listOf("dad", "father", "appa", "அப்பா"),
        "அண்ணா" to listOf("அண்ணா", "anna", "brother", "bro"),
        "anna" to listOf("anna", "அண்ணா", "brother", "bro"),
        "அக்கா" to listOf("அக்கா", "akka", "sister", "sis"),
        "akka" to listOf("akka", "அக்கா", "sister", "sis"),
        "தம்பி" to listOf("தம்பி", "thambi", "brother"),
        "தங்கச்சி" to listOf("தங்கச்சி", "thangachi", "sister")
    )

    fun hasReadContactsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Checks if the input looks like a direct dialable phone number (at least 3 digits).
     */
    fun extractDirectPhoneNumber(rawTarget: String): String? {
        val cleaned = rawTarget.trim().replace(Regex("[\\s\\-()]+"), "")
        if (cleaned.matches(Regex("^\\+?\\d{3,15}$"))) {
            return cleaned
        }
        return null
    }

    /**
     * Formats a phone number for https://api.whatsapp.com/send?phone=<digits>.
     * Prepends Indian country code (91) when given a 10-digit local number.
     */
    fun normalizePhoneForWhatsApp(rawNumber: String): String {
        val digits = rawNumber.filter { it.isDigit() }
        return if (digits.length == 10) "91$digits" else digits
    }

    /**
     * Resolves a contact display name and phone number from ContactsContract.
     * Supports Tamil kinship terms (e.g., "அம்மா" -> "Amma" / "Mom").
     */
    fun findPhoneNumberByName(context: Context, rawQuery: String): Pair<String, String>? {
        if (!hasReadContactsPermission(context)) return null
        val query = rawQuery.trim()
        if (query.isEmpty()) return null

        val candidateTerms = buildList {
            add(query)
            kinshipAliases[query.lowercase()]?.let { addAll(it) }
            // Strip common Tamil dative suffix ("-க்கு" / "-ukku") if present
            val stripped = query
                .removeSuffix("வுக்கு")
                .removeSuffix("க்கு")
                .removeSuffix("ukku")
                .removeSuffix("kku")
                .trim()
            if (stripped.isNotEmpty() && stripped != query) {
                add(stripped)
                kinshipAliases[stripped.lowercase()]?.let { addAll(it) }
            }
        }.distinct()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        return try {
            for (term in candidateTerms) {
                val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
                val selectionArgs = arrayOf("%$term%")
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    "${ContactsContract.CommonDataKinds.Phone.IS_PRIMARY} DESC, ${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )?.use { cursor ->
                    var fallback: Pair<String, String>? = null
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(0)?.trim().orEmpty()
                        val number = cursor.getString(1)?.trim().orEmpty()
                        if (name.isEmpty() || number.isEmpty()) continue
                        if (name.equals(term, ignoreCase = true)) {
                            return name to number
                        }
                        if (fallback == null) {
                            fallback = name to number
                        }
                    }
                    if (fallback != null) return fallback
                }
            }
            null
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query contact by name", e)
            null
        }
    }

    /**
     * Resolves an incoming phone number to a saved contact name, if READ_CONTACTS is granted.
     */
    fun findContactNameByNumber(context: Context, phoneNumber: String?): String? {
        if (!hasReadContactsPermission(context)) return null
        val number = phoneNumber?.trim().orEmpty()
        if (number.isEmpty()) return null

        return try {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(number)
            )
            context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.trim()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to lookup incoming caller number", e)
            null
        }
    }
}
