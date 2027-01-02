package org.ctc.api.service

import org.ctc.shared.utils.FileUtils
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile

@Service
class IpfsService {

    fun uploadFile(file: MultipartFile): String {
        return FileUtils.uploadFile(file.bytes, file.originalFilename ?: "upload.bin")
    }

    fun uploadJson(json: String, fileName: String = "scene.json"): String {
        return FileUtils.uploadJson(json, fileName)
    }

    fun downloadFile(ipfsHash: String): ByteArray {
        return FileUtils.downloadFile(ipfsHash)
    }
}
