package com.example.accessoriesmanager.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@IgnoreExtraProperties
data class Accessory(
    @DocumentId
    var id: String = "",
    var name: String = "",
    var price: Long = 0L,
    /** Solo sirve para vehículos que empiecen por alguno de estos textos; vacío = todos. */
    var vehiclePrefixes: List<String> = emptyList(),
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null
)
