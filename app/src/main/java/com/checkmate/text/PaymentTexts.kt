package com.checkmate.text

import com.checkmate.R
import com.checkmate.data.db.entity.UserSettingsEntity
import com.checkmate.domain.PaymentMessageStrings

/** L10N-1: the payment builder's words, read from resources in the app's language. */
fun StringResolver.paymentMessageStrings(): PaymentMessageStrings = PaymentMessageStrings(
    yourShare = get(R.string.payment_your_share),
    defaultMerchant = get(R.string.payment_default_merchant),
    groupHeader = get(R.string.payment_group_header),
    groupHeaderWithSender = get(R.string.payment_group_header_sender),
    signature = get(R.string.payment_signature),
    locale = locale,
)

/** The default template in the app's language (resource `default_message_template`). */
fun StringResolver.defaultMessageTemplate(): String = get(R.string.default_message_template)

/** The template to fill: the user's own, or the default in the app's language when none is set. */
fun StringResolver.messageTemplate(settings: UserSettingsEntity): String =
    if (settings.usesDefaultTemplate) defaultMessageTemplate() else settings.messageTemplate
