package net.meekorah.hestia.domain.label

import net.meekorah.hestia.domain.model.Contact

class CityLabelProvider : SyntheticLabelProvider {

    override val source = LabelSource.CITY

    override fun computeLabels(contact: Contact, context: ProviderContext): List<SyntheticLabel> {
        val cities = contact.addressEntries.mapNotNull { entry ->
            entry.city?.trim()?.takeIf { it.isNotBlank() }
                ?: extractCityFromAddress(entry.address)
        }.distinct()

        return cities.map { city ->
            SyntheticLabel(
                id = "city:${city.lowercase()}",
                displayName = city,
                source = LabelSource.CITY
            )
        }
    }

    private fun extractCityFromAddress(address: String): String? {
        // Fallback: try to extract city from formatted address.
        // Common format: "Street\nPostcode City\nCountry" or "Street, City, Country"
        val lines = address.split("\n").map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size >= 2) {
            // Second line often contains "postcode city"
            val secondLine = lines[1]
            val withoutPostcode = secondLine.replace(Regex("^\\d{4,6}\\s+"), "")
            if (withoutPostcode.isNotBlank() && withoutPostcode != secondLine.trim()) {
                return withoutPostcode.trim()
            }
        }
        return null
    }
}
