/*
 * SPDX-FileCopyrightText: 2026 BMobile / LineageOS contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package android.app;

import android.annotation.IntDef;
import android.annotation.NonNull;
import android.annotation.Nullable;
import android.os.Parcel;
import android.os.Parcelable;
import android.text.TextUtils;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/**
 * Structured payload for a vendor-only SystemUI top alert banner.
 *
 * @hide
 */
public final class BmobileAlerterRequest implements Parcelable {

    public static final int STYLE_INFO = 0;
    public static final int STYLE_SUCCESS = 1;
    public static final int STYLE_WARNING = 2;
    public static final int STYLE_ERROR = 3;

    /** Maximum title length accepted by the server gate. */
    public static final int MAX_TITLE_LENGTH = 64;
    /** Maximum body length accepted by the server gate. */
    public static final int MAX_TEXT_LENGTH = 256;
    /** Minimum auto-dismiss duration. */
    public static final long MIN_DURATION_MS = 2_000L;
    /** Maximum auto-dismiss duration for app callers. */
    public static final long MAX_DURATION_MS = 10_000L;
    /** Maximum auto-dismiss duration for system_server notices. */
    public static final long MAX_SYSTEM_DURATION_MS = 60_000L;
    /** Maximum action buttons per banner. */
    public static final int MAX_ACTIONS = 2;

    @IntDef({
            STYLE_INFO,
            STYLE_SUCCESS,
            STYLE_WARNING,
            STYLE_ERROR,
    })
    @Retention(RetentionPolicy.SOURCE)
    public @interface AlertStyle {
    }

    /** Caller package name; validated against Binder UID. */
    @NonNull
    public String packageName = "";
    /** Unique token for hide/coalesce; caller-generated. */
    @NonNull
    public String token = "";
    /** Set by system_server from Binder.getCallingUid(). */
    public int uid;
    @Nullable
    public CharSequence title;
    @Nullable
    public CharSequence text;
    @AlertStyle
    public int style = STYLE_INFO;
    public long durationMs = 4_000L;
    public int displayId = 0;
    /** When true, the banner stays until dismissed or an action is used. */
    public boolean persistent = false;
    @Nullable
    public BmobileAlerterAction[] actions;

    public BmobileAlerterRequest() {
    }

    private BmobileAlerterRequest(Parcel in) {
        packageName = in.readString();
        token = in.readString();
        uid = in.readInt();
        title = in.readCharSequence();
        text = in.readCharSequence();
        style = in.readInt();
        durationMs = in.readLong();
        displayId = in.readInt();
        persistent = in.readInt() != 0;
        actions = in.createTypedArray(BmobileAlerterAction.CREATOR);
    }

    @Override
    public void writeToParcel(@NonNull Parcel dest, int flags) {
        dest.writeString(packageName);
        dest.writeString(token);
        dest.writeInt(uid);
        dest.writeCharSequence(title);
        dest.writeCharSequence(text);
        dest.writeInt(style);
        dest.writeLong(durationMs);
        dest.writeInt(displayId);
        dest.writeInt(persistent ? 1 : 0);
        dest.writeTypedArray(actions, flags);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Creator<BmobileAlerterRequest> CREATOR = new Creator<>() {
        @Override
        public BmobileAlerterRequest createFromParcel(Parcel in) {
            return new BmobileAlerterRequest(in);
        }

        @Override
        public BmobileAlerterRequest[] newArray(int size) {
            return new BmobileAlerterRequest[size];
        }
    };

    /** Returns a sanitized copy safe to forward to SystemUI. */
    @NonNull
    public BmobileAlerterRequest sanitized() {
        BmobileAlerterRequest copy = new BmobileAlerterRequest();
        copy.packageName = packageName != null ? packageName : "";
        copy.token = token != null ? token : "";
        copy.uid = uid;
        copy.title = truncate(title, MAX_TITLE_LENGTH);
        copy.text = truncate(text, MAX_TEXT_LENGTH);
        copy.style = sanitizeStyle(style);
        copy.durationMs = clampDuration(durationMs);
        copy.displayId = displayId;
        copy.persistent = persistent;
        copy.actions = sanitizeActions(actions);
        return copy;
    }

    /** Returns a sanitized copy for trusted system_server callers. */
    @NonNull
    public BmobileAlerterRequest sanitizedForSystem() {
        BmobileAlerterRequest copy = sanitized();
        copy.durationMs = clampSystemDuration(copy.durationMs, copy.persistent);
        return copy;
    }

    public boolean hasVisibleContent() {
        return !TextUtils.isEmpty(title) || !TextUtils.isEmpty(text);
    }

    public boolean hasActions() {
        return actions != null && actions.length > 0;
    }

    private static CharSequence truncate(@Nullable CharSequence value, int maxLen) {
        if (value == null) {
            return null;
        }
        if (value.length() <= maxLen) {
            return value;
        }
        return value.subSequence(0, maxLen);
    }

    private static int sanitizeStyle(int style) {
        if (style < STYLE_INFO || style > STYLE_ERROR) {
            return STYLE_INFO;
        }
        return style;
    }

    private static long clampDuration(long durationMs) {
        if (durationMs < MIN_DURATION_MS) {
            return MIN_DURATION_MS;
        }
        if (durationMs > MAX_DURATION_MS) {
            return MAX_DURATION_MS;
        }
        return durationMs;
    }

    private static long clampSystemDuration(long durationMs, boolean persistent) {
        if (persistent) {
            return MAX_SYSTEM_DURATION_MS;
        }
        if (durationMs < MIN_DURATION_MS) {
            return MIN_DURATION_MS;
        }
        if (durationMs > MAX_SYSTEM_DURATION_MS) {
            return MAX_SYSTEM_DURATION_MS;
        }
        return durationMs;
    }

    @Nullable
    private static BmobileAlerterAction[] sanitizeActions(@Nullable BmobileAlerterAction[] raw) {
        if (raw == null || raw.length == 0) {
            return null;
        }
        int count = Math.min(raw.length, MAX_ACTIONS);
        BmobileAlerterAction[] copy = new BmobileAlerterAction[count];
        int written = 0;
        for (int i = 0; i < count; i++) {
            BmobileAlerterAction action = raw[i];
            if (action == null || !action.hasLabel()) {
                continue;
            }
            copy[written++] = action.sanitized();
        }
        if (written == 0) {
            return null;
        }
        if (written == copy.length) {
            return copy;
        }
        BmobileAlerterAction[] trimmed = new BmobileAlerterAction[written];
        System.arraycopy(copy, 0, trimmed, 0, written);
        return trimmed;
    }
}
