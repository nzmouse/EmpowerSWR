package com.empowerswr.luksave.ui.contact

import com.google.gson.JsonObject

/** What the worker typed on the contact screen, already trimmed and capped. */
data class ContactForm(
    val phone: String,
    val phone2: String,
    val aunzPhone: String,
    val email: String,
    val whatsappNo: String,
    val imoNo: String,
    val facebook: String,
    val messenger: String
) {
    /**
     * Same key names the V3.0 app sent (phone, phone2, aunzPhone, email) plus the new ones. Built with Gson
     * so quotes in a name cannot break the JSON. The server stores new_value as this JSON string.
     */
    fun toJsonString(): String = JsonObject().apply {
        addProperty("phone", phone)
        addProperty("phone2", phone2)
        addProperty("aunzPhone", aunzPhone)
        addProperty("email", email)
        addProperty("whatsappNo", whatsappNo)
        addProperty("imoNo", imoNo)
        addProperty("socialFB", facebook)
        addProperty("socialMessenger", messenger)
    }.toString()

    companion object {
        fun build(
            phone: String, phone2: String, aunzPhone: String, email: String,
            whatsappNo: String, imoNo: String, facebook: String, messenger: String
        ) = ContactForm(
            phone = ContactNumbers.cleanPhone(phone),
            phone2 = ContactNumbers.cleanPhone(phone2),
            aunzPhone = ContactNumbers.cleanPhone(aunzPhone),
            email = ContactNumbers.cleanText(email, ContactNumbers.MAX_EMAIL),
            whatsappNo = ContactNumbers.cleanPhone(whatsappNo),
            imoNo = ContactNumbers.cleanPhone(imoNo),
            facebook = ContactNumbers.cleanText(facebook, ContactNumbers.MAX_SOCIAL),
            messenger = ContactNumbers.cleanText(messenger, ContactNumbers.MAX_SOCIAL)
        )
    }
}
