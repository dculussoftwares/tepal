plugins {
    alias(libs.plugins.android.asset.pack)
}

// What reads text in photos. Google Play downloads it only when the person asks for it.
assetPack {
    packName = "textmodel"
    dynamicDelivery {
        deliveryType = "on-demand"
    }
}
