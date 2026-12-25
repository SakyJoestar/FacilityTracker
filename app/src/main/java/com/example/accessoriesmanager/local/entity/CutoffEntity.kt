package com.example.accessoriesmanager.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.accessoriesmanager.model.Cutoff
import java.time.LocalDate

/** Un corte guardado en el teléfono. Las fechas van como número de día, sin hora ni zona horaria. */
@Entity(tableName = "cutoffs")
data class CutoffEntity(
    @PrimaryKey val id: String,
    val fromDay: Long,
    val toDay: Long
)

fun Cutoff.toEntity(): CutoffEntity = CutoffEntity(id, from.toEpochDay(), to.toEpochDay())

fun CutoffEntity.toModel(): Cutoff = Cutoff(LocalDate.ofEpochDay(fromDay), LocalDate.ofEpochDay(toDay), id)
