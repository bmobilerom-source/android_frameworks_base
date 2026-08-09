/*
 * SPDX-FileCopyrightText: 2026 BMobile / LineageOS contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package android.app;

import android.annotation.NonNull;
import android.annotation.Nullable;
import android.os.Parcel;
import android.os.Parcelable;
import android.text.TextUtils;

/**
 * Optional action button on a vendor SystemUI top alert banner.
 *
 * @hide
 */
public final class BmobileAlerterAction implements Parcelable {

    /** Maximum label length accepted by the server gate. */
    public static final int MAX_LABEL_LENGTH = 24;

    @NonNull
    public String label = "";
    /** When null, tapping only dismisses the banner. */
    @Nullable
    public PendingIntent pendingIntent;

    public BmobileAlerterAction() {
    }

    public BmobileAlerterAction(@NonNull String label, @Nullable PendingIntent pendingIntent) {
        this.label = label;
        this.pendingIntent = pendingIntent;
    }

    private BmobileAlerterAction(Parcel in) {
        label = in.readString();
        pendingIntent = in.readTypedObject(PendingIntent.CREATOR);
    }

    @Override
    public void writeToParcel(@NonNull Parcel dest, int flags) {
        dest.writeString(label);
        dest.writeTypedObject(pendingIntent, flags);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Creator<BmobileAlerterAction> CREATOR = new Creator<>() {
        @Override
        public BmobileAlerterAction createFromParcel(Parcel in) {
            return new BmobileAlerterAction(in);
        }

        @Override
        public BmobileAlerterAction[] newArray(int size) {
            return new BmobileAlerterAction[size];
        }
    };

    @NonNull
    public BmobileAlerterAction sanitized() {
        BmobileAlerterAction copy = new BmobileAlerterAction();
        copy.label = truncate(label, MAX_LABEL_LENGTH);
        copy.pendingIntent = pendingIntent;
        return copy;
    }

    public boolean hasLabel() {
        return !TextUtils.isEmpty(label);
    }

    private static String truncate(@Nullable String value, int maxLen) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxLen) {
            return value;
        }
        return value.substring(0, maxLen);
    }
}
