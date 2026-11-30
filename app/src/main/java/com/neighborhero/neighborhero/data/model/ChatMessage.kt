package com.neighborhero.neighborhero.data.model

data class ChatMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val senderInitials: String,
    val messageText: String,
    val timestamp: String,
    val isUser: Boolean,
    val conversationId: String? = null,
    val attachmentCode: String? = null,
    val attachmentTitle: String? = null
)

data class ChatConversation(
    val id: String,
    val requestId: String? = null,
    val partnerId: String,
    val partnerName: String,
    val partnerAvatar: String? = null,
    val lastMessage: String = "",
    val lastMessageTime: String = ""
)
