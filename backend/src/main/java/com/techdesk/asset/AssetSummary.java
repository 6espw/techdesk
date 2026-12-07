package com.techdesk.asset;

/** Short form of an asset, embedded in tickets. */
public record AssetSummary(Long id, String assetTag, String name) {

    /** Returns {@code null} when no asset is linked. */
    public static AssetSummary from(Asset asset) {
        if (asset == null) {
            return null;
        }
        return new AssetSummary(asset.getId(), asset.getAssetTag(), asset.getName());
    }
}
