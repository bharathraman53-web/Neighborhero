package com.neighborhero.neighborhero.data.network.dto

import com.google.gson.annotations.SerializedName

data class SendMessageDto(
    @SerializedName("message_text") val messageText: String,
    @SerializedName("conversation_id") val conversationId: String? = null,
    @SerializedName("recipient_id") val recipientId: String? = null,
    @SerializedName("client_message_id") val clientMessageId: String? = null,
    @SerializedName("attachment_code") val attachmentCode: String? = null,
    @SerializedName("attachment_title") val attachmentTitle: String? = null
)

data class ChatMessageDto(
    @SerializedName("id") val id: String,
    @SerializedName("conversation_id") val conversationId: String? = null,
    @SerializedName("sender_id") val senderId: String,
    @SerializedName("client_message_id") val clientMessageId: String? = null,
    @SerializedName("sender_name") val senderName: String,
    @SerializedName("sender_initials") val senderInitials: String = "NH",
    @SerializedName("message_text") val messageText: String,
    @SerializedName("timestamp") val timestamp: String,
    @SerializedName("is_user") val isUser: Boolean,
    @SerializedName("attachment_code") val attachmentCode: String? = null,
    @SerializedName("attachment_title") val attachmentTitle: String? = null
)

data class ChatConversationDto(
    @SerializedName("id") val id: String,
    @SerializedName("request_id") val requestId: String? = null,
    @SerializedName("partner_id") val partnerId: String,
    @SerializedName("partner_name") val partnerName: String,
    @SerializedName("partner_avatar") val partnerAvatar: String? = null,
    @SerializedName("last_message") val lastMessage: String = "",
    @SerializedName("last_message_time") val lastMessageTime: String = ""
)
