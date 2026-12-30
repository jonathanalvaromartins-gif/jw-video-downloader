package org.jwvd.portability.qa;
final class DownloadFormat {
    static String audioName(String video,int bitrate) {
        if(bitrate!=96&&bitrate!=128&&bitrate!=192)throw new IllegalArgumentException("Débit MP3 invalide");
        return MediaPolicy.safeName(video.replaceFirst("(?i)\\.mp4$",""))+"-"+bitrate+"k.mp3";
    }
}
