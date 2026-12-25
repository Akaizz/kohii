/*
 * Copyright (c) 2019 Nam Nguyen, nam@ene.im
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(UnstableApi::class)

package kohii.v1.exoplayer

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.BandwidthMeter
import kohii.v1.media.Media

class HybridMediaItem(
  val media: Media,
  val mediaSource: MediaSource,
) : Media by media, MediaSource by mediaSource {
  // Media3 1.11 declares this as a Java default method of MediaSource (which ends up throwing an
  // IllegalStateException), and Kotlin's interface delegation does not forward default methods.
  override fun prepareSource(
    caller: MediaSource.MediaSourceCaller,
    playerId: PlayerId,
    bandwidthMeter: BandwidthMeter,
  ) = mediaSource.prepareSource(caller, playerId, bandwidthMeter)
}
