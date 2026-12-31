plugins {
    alias(libs.plugins.android.asset.pack)
}

// The two face models. Google Play downloads them only when the person turns on face groups.
assetPack {
    packName = "facemodel"
    dynamicDelivery {
        deliveryType = "on-demand"
    }
}
