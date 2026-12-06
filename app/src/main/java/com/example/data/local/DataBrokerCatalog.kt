package com.example.data.local

import com.example.data.model.BrokerCategory
import com.example.data.model.DataBrokerEntry

object DataBrokerCatalog {

    val entries: List<DataBrokerEntry> = listOf(
        DataBrokerEntry(
            id = "experian",
            name = "Experian",
            category = BrokerCategory.CREDIT_BUREAU,
            description = "Consumer credit reporting agency maintaining credit files, loan/account histories, and identity verification records.",
            dataCategories = listOf("Credit History", "Addresses", "Employment History", "Public Records"),
            regions = "US, UK, Global",
            privacyPolicyUrl = "https://www.experian.com/privacy/index",
            optOutUrl = "https://www.experian.com/freeze/center.html",
            hasAutomatedIntegration = false,
            verificationNote = "Credit Bureau • Official security freeze & privacy portal link (manual action required).",
        ),
        DataBrokerEntry(
            id = "equifax",
            name = "Equifax",
            category = BrokerCategory.CREDIT_BUREAU,
            description = "Major credit bureau collecting financial tradelines, credit inquiries, and identity verification telemetry.",
            dataCategories = listOf("Credit Tradelines", "Inquiries", "Addresses", "Identity Metadata"),
            regions = "US, Canada, UK, Global",
            privacyPolicyUrl = "https://www.equifax.com/privacy/",
            optOutUrl = "https://www.equifax.com/personal/credit-report-services/credit-freeze/",
            hasAutomatedIntegration = false,
            verificationNote = "Credit Bureau • Official freeze & opt-out portal link (manual action required).",
        ),
        DataBrokerEntry(
            id = "transunion",
            name = "TransUnion",
            category = BrokerCategory.CREDIT_BUREAU,
            description = "Global credit reporting bureau and risk intelligence processor handling consumer credit files and fraud signals.",
            dataCategories = listOf("Credit Files", "Payment History", "Addresses", "Collections"),
            regions = "US, UK, Global",
            privacyPolicyUrl = "https://www.transunion.com/privacy",
            optOutUrl = "https://www.transunion.com/credit-freeze",
            hasAutomatedIntegration = false,
            verificationNote = "Credit Bureau • Official freeze & privacy rights link (manual action required).",
        ),
        DataBrokerEntry(
            id = "acxiom",
            name = "Acxiom",
            category = BrokerCategory.ENTERPRISE_AGGREGATOR,
            description = "Enterprise marketing & consumer data broker aggregating demographic, household, and commercial segments for businesses.",
            dataCategories = listOf("Demographics", "Marketing Segments", "Household Metadata", "Contact Info"),
            regions = "US, EU/UK",
            privacyPolicyUrl = "https://www.acxiom.com/about-us/privacy/",
            optOutUrl = "https://isapps.acxiom.com/optout/optout.aspx",
            hasAutomatedIntegration = false,
            verificationNote = "Enterprise Data Broker • Official consumer opt-out request portal.",
        ),
        DataBrokerEntry(
            id = "lexisnexis",
            name = "LexisNexis Risk Solutions",
            category = BrokerCategory.ENTERPRISE_AGGREGATOR,
            description = "Commercial public-records and risk intelligence provider serving legal, insurance, and identity verification markets.",
            dataCategories = listOf("Public Records", "Property Deeds", "Court Filings", "Address History"),
            regions = "US, Global",
            privacyPolicyUrl = "https://risk.lexisnexis.com/privacy-policy",
            optOutUrl = "https://optout.lexisnexis.com/",
            hasAutomatedIntegration = false,
            verificationNote = "Enterprise Data Broker • Official opt-out & consumer disclosure portal.",
        ),
        DataBrokerEntry(
            id = "spokeo",
            name = "Spokeo",
            category = BrokerCategory.PEOPLE_SEARCH_BROKER,
            description = "Consumer people-search site indexing public phone, address, social username, and court record aggregations.",
            dataCategories = listOf("Name & Aliases", "Past Addresses", "Phone Numbers", "Social Handles"),
            regions = "US",
            privacyPolicyUrl = "https://www.spokeo.com/privacy",
            optOutUrl = "https://www.spokeo.com/optout",
            hasAutomatedIntegration = false,
            verificationNote = "People-Search Broker • Manual URL opt-out flow via Spokeo portal.",
        ),
        DataBrokerEntry(
            id = "whitepages",
            name = "Whitepages",
            category = BrokerCategory.PEOPLE_SEARCH_BROKER,
            description = "Public directory and people-lookup service publishing residential listings, phone ownership, and background links.",
            dataCategories = listOf("Phone Numbers", "Addresses", "Relatives", "Background Links"),
            regions = "US",
            privacyPolicyUrl = "https://www.whitepages.com/privacy",
            optOutUrl = "https://www.whitepages.com/suppression-requests",
            hasAutomatedIntegration = false,
            verificationNote = "People-Search Broker • Official suppression request link.",
        ),
        DataBrokerEntry(
            id = "beenverified",
            name = "BeenVerified",
            category = BrokerCategory.PEOPLE_SEARCH_BROKER,
            description = "Consumer background and people-search aggregator compiling public contact, vehicle, and social records.",
            dataCategories = listOf("Contact Info", "Addresses", "Associates", "Public Filings"),
            regions = "US",
            privacyPolicyUrl = "https://www.beenverified.com/about/privacy/",
            optOutUrl = "https://www.beenverified.com/app/optout/search",
            hasAutomatedIntegration = false,
            verificationNote = "People-Search Broker • Official opt-out search portal.",
        ),
        DataBrokerEntry(
            id = "intelius",
            name = "Intelius",
            category = BrokerCategory.PEOPLE_SEARCH_BROKER,
            description = "People-search and public-record aggregator operated under PeopleConnect publishing directory summaries.",
            dataCategories = listOf("Addresses", "Phone History", "Relatives", "Public Records"),
            regions = "US",
            privacyPolicyUrl = "https://www.intelius.com/privacy-policy/",
            optOutUrl = "https://suppression.peopleconnect.us/",
            hasAutomatedIntegration = false,
            verificationNote = "People-Search Broker • Uses PeopleConnect suppression portal.",
        ),
        DataBrokerEntry(
            id = "radaris",
            name = "Radaris",
            category = BrokerCategory.PEOPLE_SEARCH_BROKER,
            description = "Public profile aggregator compiling business filings, property data, mentions, and phone/address summaries.",
            dataCategories = listOf("Profiles", "Addresses", "Business Filings", "Mentions"),
            regions = "US, Global",
            privacyPolicyUrl = "https://radaris.com/page/privacy",
            optOutUrl = "https://radaris.com/control/privacy",
            hasAutomatedIntegration = false,
            verificationNote = "People-Search Broker • Official privacy removal control page.",
        ),
        DataBrokerEntry(
            id = "truepeoplesearch",
            name = "TruePeopleSearch",
            category = BrokerCategory.PEOPLE_SEARCH_BROKER,
            description = "Free people-lookup directory surfacing public addresses, phone associations, and possible relatives.",
            dataCategories = listOf("Addresses", "Phone Numbers", "Email Hints", "Relatives"),
            regions = "US",
            privacyPolicyUrl = "https://www.truepeoplesearch.com/privacy",
            optOutUrl = "https://www.truepeoplesearch.com/removal",
            hasAutomatedIntegration = false,
            verificationNote = "People-Search Broker • Official record removal link.",
        ),
    )

    fun search(
        query: String,
        category: BrokerCategory? = null,
    ): List<DataBrokerEntry> {
        val clean = query.trim()
        return entries.filter { entry ->
            val categoryOk = category == null || entry.category == category
            val queryOk = clean.isBlank() ||
                entry.name.contains(clean, ignoreCase = true) ||
                entry.description.contains(clean, ignoreCase = true) ||
                entry.regions.contains(clean, ignoreCase = true) ||
                entry.dataCategories.any { it.contains(clean, ignoreCase = true) }
            categoryOk && queryOk
        }
    }
}
