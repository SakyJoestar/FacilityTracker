package com.example.accessoriesmanager.model

/** El catálogo de accesorios visto desde un vehículo: los que se ofrecen y los que no son para él. */
data class AccessoriesForVehicle(val offered: List<Accessory>, val hidden: List<Accessory>)

/**
 * Se ofrecen los accesorios de la marca del vehículo y los que son para todas las marcas.
 *
 * El vehículo también se puede escribir a mano ([fromCatalog] = false). Si ese texto no coincide con la
 * marca de ningún accesorio se ofrecen todos, porque no se sabe la marca: puede estar a medio escribir
 * o ser solo el modelo ("Swift").
 */
fun List<Accessory>.forVehicle(vehicleLabel: String, fromCatalog: Boolean): AccessoriesForVehicle {
    val isKnownBrand = fromCatalog ||
        any { it.vehiclePrefixes.isNotEmpty() && matchesVehiclePrefixes(vehicleLabel, it.vehiclePrefixes) }
    if (vehicleLabel.isBlank() || !isKnownBrand) return AccessoriesForVehicle(offered = this, hidden = emptyList())

    val (offered, hidden) = partition { matchesVehiclePrefixes(vehicleLabel, it.vehiclePrefixes) }
    return AccessoriesForVehicle(offered, hidden)
}

/** Nombres de los accesorios ya agregados a la instalación que están en [catalog], sin repetir. */
fun List<InstalledAccessory>.namesIn(catalog: List<Accessory>): List<String> {
    val ids = catalog.map { it.id }.toSet()
    return filter { it.accessoryId in ids }.mapNotNull { it.name }.distinct()
}
