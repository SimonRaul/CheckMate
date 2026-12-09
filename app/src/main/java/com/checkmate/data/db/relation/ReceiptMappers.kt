package com.checkmate.data.db.relation

import com.checkmate.data.db.entity.MateEntity
import com.checkmate.domain.model.DraftItem
import com.checkmate.domain.model.DraftMate
import com.checkmate.domain.model.MateShare
import com.checkmate.domain.model.ReceiptDraft

/**
 * Turns a saved receipt back into the domain model, so the same message/link code
 * works for "Resend" on the detail screen. Database ids become the string keys.
 */
fun ReceiptWithDetails.toDraft(): ReceiptDraft = ReceiptDraft(
    merchantName = receipt.merchantName,
    receiptDate = receipt.receiptDate,
    currency = receipt.currency,
    items = items.map { (item, assignments) ->
        DraftItem(
            key = item.id.toString(),
            name = item.name,
            quantityMilli = item.quantityMilli,
            unitPriceMinor = item.unitPriceMinor,
            totalPriceMinor = item.totalPriceMinor,
            assignments = assignments.associate { it.mateId.toString() to it.shareWeight },
        )
    },
    mates = mates.map { DraftMate(key = it.id.toString(), displayName = it.displayName, isPayer = it.isPayer, contactId = it.contactId) },
    tipMinor = receipt.tipMinor,
    tipPercent = receipt.tipPercent,
    imagePath = receipt.imagePath,
    note = receipt.note,
)

fun MateEntity.toShare(): MateShare = MateShare(id.toString(), subtotalMinor, tipShareMinor)
