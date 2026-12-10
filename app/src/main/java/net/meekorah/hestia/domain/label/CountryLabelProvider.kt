package net.meekorah.hestia.domain.label

import net.meekorah.hestia.domain.model.Contact

class CountryLabelProvider : SyntheticLabelProvider {

    override val source = LabelSource.COUNTRY

    override fun computeLabels(contact: Contact, context: ProviderContext): List<SyntheticLabel> {
        val countries = contact.addressEntries.mapNotNull { entry ->
            entry.country?.trim()?.takeIf { it.isNotBlank() }
                ?: extractCountryFromAddress(entry.address)
        }.distinct()

        return countries.map { country ->
            SyntheticLabel(
                id = "country:${country.lowercase()}",
                displayName = country,
                source = LabelSource.COUNTRY
            )
        }
    }

    private fun extractCountryFromAddress(address: String): String? {
        // Fallback: last line of a multi-line address is often the country
        val lines = address.split("\n").map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size >= 3) {
            val lastLine = lines.last()
            // Heuristic: country lines are typically short text without digits
            if (lastLine.length <= 40 && !lastLine.any { it.isDigit() }) {
                return lastLine
            }
        }
        return null
    }
}
