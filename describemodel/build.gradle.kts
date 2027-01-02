plugins {
    alias(libs.plugins.android.asset.pack)
}

// The model for search by description. Google Play downloads it only when the person turns that on.
assetPack {
    packName = "describemodel"
    dynamicDelivery {
        deliveryType = "on-demand"
    }
}
