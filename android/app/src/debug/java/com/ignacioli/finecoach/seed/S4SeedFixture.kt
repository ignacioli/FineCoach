// fictional-data: public summaries for existing synthetic walkthrough students only.
package com.ignacioli.finecoach.seed

import org.json.JSONObject

/** Adds no rows or identities; the installer inventory remains asset-authoritative. */
internal object S4SeedFixture {
    val archiveRole = S3SeedFixture.Role.trends
    val shareRole = S3SeedFixture.Role.gains

    fun extend(base: String): String {
        val root = JSONObject(base)
        for (role in listOf(archiveRole, shareRole)) {
            val latest = root.objects("sessions")
                .filter { it.getInt("studentID") == role.number && "multi" in it.strings("variants") }
                .maxBy { it.getLong("finishOffsetSeconds") }
            latest.put("summary", JSONObject()
                .put("scenario", "T060 fictional public summary")
                .put("publicSummary", "虚构走查总结：动作控制更加稳定，下次继续保持。")
                .put("offsetSeconds", latest.getLong("finishOffsetSeconds") + 60))
        }
        return root.toString()
    }
}
