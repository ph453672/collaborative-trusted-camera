package org.ctc.api.error.exceptions

open class ImageException(code: Int, message: String) : DomainException(code, message)

class NoFileUploadedException : ImageException(201, "No file uploaded.")
class FileStorageFailedException : ImageException(202, "Could not store the file.")
class SceneNotFoundException : ImageException(203, "Scene not found.")
class UploadWindowClosedException : ImageException(204, "The upload window of this scene is closed.")
class NotInSceneException : ImageException(205, "This device did not receive the trigger of this scene.")
class PhotoAlreadyUploadedException : ImageException(206, "This device already uploaded a photo for this scene.")