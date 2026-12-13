package hunoia.luno.settings.model

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.core.formatByteSize
import hunoia.luno.facade.CutoutModelUiState
import hunoia.luno.facade.LocalFacades
import hunoia.luno.facade.ModelDownloadState
import hunoia.luno.facade.OcrRecStrategy
import hunoia.luno.facade.PpModelUiState
import hunoia.luno.settings.R
import hunoia.luno.ui.component.page.LunoPage
import kotlinx.coroutines.launch

/**
 * 模型管理页：集中管理 OCR 与抠图模型（下载 / 识别档位切换 / 删除）。
 *
 * 模型均按需下载到应用私有目录，不再随 APK 打包。OCR 档位即需要下载的 rec 集合：
 * 单档 320 / 640 / 960，或「自动 320+640」（短行走 320 更快、宽行用 640）。
 */
@Composable
fun ModelSettingsScreen(
    onBack: () -> Unit,
) {
    val facades = LocalFacades.current
    val scope = rememberCoroutineScope()
    val ocr by facades.ocrModels.state.collectAsStateWithLifecycle()
    val cutout by facades.cutoutModels.state.collectAsStateWithLifecycle()
    val pp = ocr.pp

    val strategies = OcrRecStrategy.entries
    val strategyLabels = listOf(
        stringResource(R.string.model_rec_320),
        stringResource(R.string.model_rec_640),
        stringResource(R.string.model_rec_960),
        stringResource(R.string.model_rec_auto),
    )
    // 已下载档位反推当前策略；还没下载时默认单档 640。
    val currentStrategy = pp.strategy ?: OcrRecStrategy.SINGLE_640
    val ocrDownloading = pp.state is ModelDownloadState.Downloading
    val cutoutDownloading = cutout.state is ModelDownloadState.Downloading

    LunoPage(
        title = stringResource(R.string.model_settings_title),
        onBack = onBack,
    ) {
        column {
            // ---- OCR（PP-OCRv6）----
            section(
                title = stringResource(R.string.model_ocr_group),
                badgeText = ocrBadge(pp.state),
                badgeError = pp.state is ModelDownloadState.Failed,
            ) {
                row(
                    title = stringResource(R.string.model_ocr_state),
                    subtitle = ocrDetail(pp),
                    subtitleColor = subtitleColor(pp.state),
                )
                dropdownRow(
                    title = stringResource(R.string.model_rec_tier),
                    subtitle = stringResource(R.string.model_rec_tier_hint),
                    options = strategyLabels,
                    selectedIndex = strategies.indexOf(currentStrategy).coerceAtLeast(0),
                    enabled = !ocrDownloading,
                    onSelect = { index ->
                        scope.launch { facades.ocrModels.download(strategies[index]) }
                    },
                )
                when (val state = pp.state) {
                    is ModelDownloadState.NotDownloaded -> row(
                        title = stringResource(R.string.model_download),
                        subtitle = stringResource(R.string.model_download_hint),
                        onClick = { scope.launch { facades.ocrModels.download(currentStrategy) } },
                    )

                    is ModelDownloadState.Downloading -> row(
                        title = stringResource(R.string.model_downloading),
                        subtitle = stringResource(R.string.model_downloading_progress, (state.progress * 100).toInt()),
                        enabled = false,
                    )

                    is ModelDownloadState.Failed -> row(
                        title = stringResource(R.string.model_retry),
                        subtitle = stringResource(R.string.ocr_model_pp_failed, state.message),
                        subtitleColor = MaterialTheme.colorScheme.error,
                        onClick = { scope.launch { facades.ocrModels.download(currentStrategy) } },
                    )

                    is ModelDownloadState.Ready -> Unit
                }
            }
            if (pp.recWidths.isNotEmpty()) {
                section {
                    row(
                        title = stringResource(R.string.model_delete),
                        subtitle = stringResource(R.string.model_delete_hint),
                        subtitleColor = MaterialTheme.colorScheme.error,
                        onClick = { scope.launch { facades.ocrModels.delete() } },
                    )
                }
            }

            // ---- 主体分割（一键抠图）----
            section(
                title = stringResource(R.string.model_cutout_group),
                badgeText = cutoutBadge(cutout.state),
                badgeError = cutout.state is ModelDownloadState.Failed,
            ) {
                row(
                    title = stringResource(R.string.model_cutout_state),
                    subtitle = cutoutDetail(cutout),
                    subtitleColor = subtitleColor(cutout.state),
                )
                when (val state = cutout.state) {
                    is ModelDownloadState.NotDownloaded -> row(
                        title = stringResource(R.string.model_download),
                        subtitle = stringResource(R.string.model_cutout_download_hint),
                        onClick = { scope.launch { facades.cutoutModels.download() } },
                    )

                    is ModelDownloadState.Downloading -> row(
                        title = stringResource(R.string.model_downloading),
                        subtitle = stringResource(R.string.model_downloading_progress, (state.progress * 100).toInt()),
                        enabled = false,
                    )

                    is ModelDownloadState.Failed -> row(
                        title = stringResource(R.string.model_retry),
                        subtitle = stringResource(R.string.ocr_model_pp_failed, state.message),
                        subtitleColor = MaterialTheme.colorScheme.error,
                        onClick = { scope.launch { facades.cutoutModels.download() } },
                    )

                    is ModelDownloadState.Ready -> Unit
                }
            }
            if (cutout.sizeBytes != null) {
                section {
                    row(
                        title = stringResource(R.string.model_delete),
                        subtitle = stringResource(R.string.model_delete_hint),
                        subtitleColor = MaterialTheme.colorScheme.error,
                        onClick = { scope.launch { facades.cutoutModels.delete() } },
                    )
                }
            }
        }
    }
}

@Composable
private fun subtitleColor(state: ModelDownloadState) = if (state is ModelDownloadState.Failed) {
    MaterialTheme.colorScheme.error
} else {
    MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun ocrBadge(state: ModelDownloadState): String? = when (state) {
    is ModelDownloadState.Ready -> stringResource(R.string.ocr_model_pp_ready)
    is ModelDownloadState.NotDownloaded -> stringResource(R.string.ocr_model_pp_not_downloaded)
    is ModelDownloadState.Downloading -> stringResource(R.string.ocr_model_pp_downloading)
    is ModelDownloadState.Failed -> stringResource(R.string.ocr_model_pp_error)
}

@Composable
private fun cutoutBadge(state: ModelDownloadState): String? = ocrBadge(state)

@Composable
private fun ocrDetail(pp: PpModelUiState): String {
    val base = when (val state = pp.state) {
        is ModelDownloadState.Ready -> stringResource(R.string.ocr_model_pp_ready)

        is ModelDownloadState.NotDownloaded -> stringResource(R.string.model_not_downloaded_detail)

        is ModelDownloadState.Downloading ->
            stringResource(R.string.ocr_model_pp_downloading_progress, (state.progress * 100).toInt())

        is ModelDownloadState.Failed -> stringResource(R.string.ocr_model_pp_failed, state.message)
    }
    val meta = buildList {
        pp.recWidths.takeIf { it.isNotEmpty() }?.let {
            add(stringResource(R.string.ocr_model_pp_rec, it.joinToString("/")))
        }
        pp.sizeBytes?.let { add(formatByteSize(it, fractionDigits = 0)) }
    }
    return if (meta.isEmpty()) base else stringResource(R.string.ocr_model_pp_detail, base, meta.joinToString(" · "))
}

@Composable
private fun cutoutDetail(model: CutoutModelUiState): String {
    val base = when (val state = model.state) {
        is ModelDownloadState.Ready -> stringResource(R.string.ocr_model_pp_ready)

        is ModelDownloadState.NotDownloaded -> stringResource(R.string.model_not_downloaded_detail)

        is ModelDownloadState.Downloading ->
            stringResource(R.string.ocr_model_pp_downloading_progress, (state.progress * 100).toInt())

        is ModelDownloadState.Failed -> stringResource(R.string.ocr_model_pp_failed, state.message)
    }
    val size = model.sizeBytes
    return if (size == null) base else stringResource(R.string.ocr_model_pp_detail, base, formatByteSize(size, fractionDigits = 0))
}
