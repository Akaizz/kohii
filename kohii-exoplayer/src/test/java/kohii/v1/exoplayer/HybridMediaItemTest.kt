/*
 * Copyright (c) 2026 Nam Nguyen, nam@ene.im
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

package kohii.v1.exoplayer

import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.BandwidthMeter
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class HybridMediaItemTest {
  @Test
  fun `prepareSource is forwarded to the wrapped MediaSource`() {
    val wrapped = mock<MediaSource>()
    val caller = mock<MediaSource.MediaSourceCaller>()
    val bandwidthMeter = mock<BandwidthMeter>()

    HybridMediaItem(mock(), wrapped).prepareSource(caller, PlayerId.UNSET, bandwidthMeter)

    verify(wrapped).prepareSource(caller, PlayerId.UNSET, bandwidthMeter)
  }
}
