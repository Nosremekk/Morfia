package com.ffmpegstudio.domain.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable preset representing a pre-configured multimedia conversion recipe.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ConversionPreset(
        String id,
        String name,
        String description,
        String category,
        ConversionSettings settings,
        boolean isBuiltIn
) {

    public ConversionPreset {
        id = id == null || id.isBlank() ? UUID.randomUUID().toString() : id;
        Objects.requireNonNull(name, "name must not be null");
        description = description == null ? "" : description;
        category = category == null || category.isBlank() ? "Custom" : category;
        settings = settings == null ? ConversionSettings.defaultMp4() : settings;
    }

    @Override
    public String toString() {
        return name;
    }

    public static List<ConversionPreset> getBuiltInPresets() {
        return List.of(
                new ConversionPreset(
                        "builtin-mp4-balanced",
                        "MP4 Equilibrado (Recomendado)",
                        "Bom equilíbrio entre qualidade e tamanho; funciona em qualquer dispositivo.",
                        "Geral",
                        new ConversionSettings(
                                ContainerFormat.MP4, VideoCodecOption.H264_LIBX264, AudioCodecOption.AAC,
                                PresetSpeed.MEDIUM, 23, null, 192, ResolutionPreset.ORIGINAL,
                                null, null, null, true, null, null, null
                        ),
                        true
                ),
                new ConversionPreset(
                        "builtin-mp4-hq",
                        "MP4 Alta Qualidade",
                        "Preserva o máximo de nitidez para guardar ou editar depois.",
                        "Geral",
                        new ConversionSettings(
                                ContainerFormat.MP4, VideoCodecOption.H264_LIBX264, AudioCodecOption.AAC,
                                PresetSpeed.SLOW, 18, null, 256, ResolutionPreset.ORIGINAL,
                                null, null, null, true, null, null, null
                        ),
                        true
                ),
                new ConversionPreset(
                        "builtin-h265-compact",
                        "Vídeo Compacto (Menor tamanho)",
                        "Reduz bastante o tamanho do arquivo usando compactação moderna (H.265).",
                        "Compressão",
                        new ConversionSettings(
                                ContainerFormat.MKV, VideoCodecOption.H265_LIBX265, AudioCodecOption.AAC,
                                PresetSpeed.MEDIUM, 28, null, 128, ResolutionPreset.ORIGINAL,
                                null, null, null, true, null, null, null
                        ),
                        true
                ),
                new ConversionPreset(
                        "builtin-compress-720p",
                        "Enviar no WhatsApp / 720p",
                        "Redimensiona para 720p HD para envio rápido em chats e redes sociais.",
                        "Compressão",
                        new ConversionSettings(
                                ContainerFormat.MP4, VideoCodecOption.H264_LIBX264, AudioCodecOption.AAC,
                                PresetSpeed.FAST, 25, null, 128, ResolutionPreset.P720,
                                null, null, null, true, null, null, null
                        ),
                        true
                ),
                new ConversionPreset(
                        "builtin-compress-1080p",
                        "Full HD 1080p",
                        "Reduz vídeos 4K para 1080p Full HD mantendo boa fluidez.",
                        "Compressão",
                        new ConversionSettings(
                                ContainerFormat.MP4, VideoCodecOption.H264_LIBX264, AudioCodecOption.AAC,
                                PresetSpeed.MEDIUM, 23, null, 160, ResolutionPreset.P1080,
                                null, null, null, true, null, null, null
                        ),
                        true
                ),
                new ConversionPreset(
                        "builtin-extract-mp3",
                        "Extrair Áudio (MP3)",
                        "Salva apenas o som do vídeo em arquivo MP3 compatível com qualquer player.",
                        "Áudio",
                        new ConversionSettings(
                                ContainerFormat.MP3, VideoCodecOption.NONE, AudioCodecOption.MP3_LIBMP3LAME,
                                PresetSpeed.MEDIUM, null, null, 192, ResolutionPreset.ORIGINAL,
                                null, null, null, false, null, null, null
                        ),
                        true
                ),
                new ConversionPreset(
                        "builtin-extract-flac",
                        "Extrair Áudio Sem Perdas (FLAC)",
                        "Salva o áudio com qualidade original, sem compressão.",
                        "Áudio",
                        new ConversionSettings(
                                ContainerFormat.FLAC, VideoCodecOption.NONE, AudioCodecOption.FLAC,
                                PresetSpeed.MEDIUM, null, null, 0, ResolutionPreset.ORIGINAL,
                                null, null, null, false, null, null, null
                        ),
                        true
                ),
                new ConversionPreset(
                        "builtin-gif-optimized",
                        "GIF Animado (480p)",
                        "Transforma trechos curtos em animação leve para compartilhar.",
                        "Web & Animação",
                        new ConversionSettings(
                                ContainerFormat.MP4, VideoCodecOption.H264_LIBX264, AudioCodecOption.NONE,
                                PresetSpeed.FAST, 24, null, 0, ResolutionPreset.P480,
                                null, null, 15.0, false, null, null, null
                        ),
                        true
                )
        );
    }
}
