package com.example.accessoriesmanager.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@IgnoreExtraProperties
data class Headquarter(
    @DocumentId
    var id: String? = null,
    var name: String? = null,
    var increment: Int = 0,
    /** Solo se ofrecen vehículos que empiecen por alguno de estos textos; vacío = todos. */
    var vehiclePrefixes: List<String> = emptyList(),
    var createdAt: Timestamp? = null,
    var updatedAt: Timestamp? = null
)

