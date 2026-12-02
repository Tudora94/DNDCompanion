package com.tudorEnterprises.bagofholding.dataModels.responses

import com.tudorEnterprises.bagofholding.dataModels.JournalEntry

data class GetJournalResponse(val success: Boolean, val message: String, val entries: List<JournalEntry>?)

data class JournalEntryResponse(val success: Boolean, val message: String, val entryId: Int)
