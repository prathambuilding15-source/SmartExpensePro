package com.smartexpense.pro.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector
import com.smartexpense.pro.domain.PaymentKind

/** Icon keys stored in CategoryEntity.iconKey. */
val CATEGORY_ICON_KEYS = listOf("home", "people", "bolt", "cart", "truck", "work", "campaign", "restaurant", "tax", "more", "store", "handshake", "savings", "category")

fun categoryIcon(key: String?): ImageVector = when (key) {
    "home" -> Icons.Rounded.Home
    "people" -> Icons.Rounded.People
    "bolt" -> Icons.Rounded.Bolt
    "cart" -> Icons.Rounded.ShoppingCart
    "truck" -> Icons.Rounded.LocalShipping
    "work" -> Icons.Rounded.Work
    "campaign" -> Icons.Rounded.Campaign
    "restaurant" -> Icons.Rounded.Restaurant
    "tax" -> Icons.Rounded.Receipt
    "more" -> Icons.Rounded.MoreHoriz
    "store" -> Icons.Rounded.Storefront
    "handshake" -> Icons.Rounded.Handshake
    "savings" -> Icons.Rounded.Savings
    else -> Icons.Rounded.Category
}

fun paymentKindIcon(k: PaymentKind?): ImageVector = when (k) {
    PaymentKind.CASH -> Icons.Rounded.Payments
    PaymentKind.BANK -> Icons.Rounded.AccountBalance
    PaymentKind.UPI -> Icons.Rounded.QrCode2
    PaymentKind.CARD -> Icons.Rounded.CreditCard
    PaymentKind.WALLET -> Icons.Rounded.AccountBalanceWallet
    PaymentKind.CHEQUE -> Icons.Rounded.Receipt
    null -> Icons.Rounded.Payments
}
