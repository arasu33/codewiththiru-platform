package com.codewiththiru.platform.feedback.provider

import android.content.Context
import com.codewiththiru.platform.android.security.KeystoreEncryptedStore
import com.codewiththiru.platform.feedback.model.FeedbackCategory
import com.codewiththiru.platform.feedback.model.FeedbackPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class EncryptedDraftStorage(
    context: Context,
) : FeedbackDraftStorageStrategy {
    private val store = KeystoreEncryptedStore(context, prefsName = PREFS_NAME)

    override suspend fun saveDraft(payload: FeedbackPayload) =
        withContext(Dispatchers.IO) {
            store.putString("draft_category_id", payload.category.id)
            store.putString("draft_category_name", payload.category.displayName)
            store.putString("draft_subject", payload.subject)
            store.putString("draft_description", payload.description)
            payload.userEmail?.let { store.putString("draft_email", it) } ?: store.remove("draft_email")
            payload.userName?.let { store.putString("draft_name", it) } ?: store.remove("draft_name")
        }

    @Suppress("ReturnCount")
    override suspend fun loadDraft(): FeedbackPayload? =
        withContext(Dispatchers.IO) {
            val catId = store.getString("draft_category_id", null) ?: return@withContext null
            val catName = store.getString("draft_category_name", null) ?: return@withContext null

            FeedbackPayload(
                category = FeedbackCategory(catId, catName),
                subject = store.getString("draft_subject", "") ?: "",
                description = store.getString("draft_description", "") ?: "",
                userEmail = store.getString("draft_email", null),
                userName = store.getString("draft_name", null),
                attachments = emptyList(),
            )
        }

    override suspend fun clearDraft() =
        withContext(Dispatchers.IO) {
            store.clear()
        }

    companion object {
        private const val PREFS_NAME = "encrypted_feedback_drafts"
    }
}
