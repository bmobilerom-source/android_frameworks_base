/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package android.app.applock;

import android.annotation.NonNull;
import android.os.Parcel;
import android.os.Parcelable;

/**
 * Metadata for a user-added protected app (launcher activity + label).
 * @hide
 */
public final class AppLockCustomApp implements Parcelable {
    /** Launcher activity class name used for enforcement. */
    public final String pageId;
    public final String packageName;
    public final String label;

    public AppLockCustomApp(@NonNull String pageId, @NonNull String packageName,
            @NonNull String label) {
        this.pageId = pageId;
        this.packageName = packageName;
        this.label = label;
    }

    private AppLockCustomApp(Parcel in) {
        pageId = in.readString();
        packageName = in.readString();
        label = in.readString();
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeString(pageId);
        dest.writeString(packageName);
        dest.writeString(label);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Creator<AppLockCustomApp> CREATOR = new Creator<>() {
        @Override
        public AppLockCustomApp createFromParcel(Parcel in) {
            return new AppLockCustomApp(in);
        }

        @Override
        public AppLockCustomApp[] newArray(int size) {
            return new AppLockCustomApp[size];
        }
    };
}
