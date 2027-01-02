package org.ctc.api.apis

import org.ctc.api.models.CreateGroupDTO
import org.ctc.api.models.ErrorResponseDTO
import org.ctc.api.models.GroupInfoDTO
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.context.request.NativeWebRequest

import java.util.Optional

@jakarta.annotation.Generated(value = ["org.openapitools.codegen.languages.KotlinSpringServerCodegen"], comments = "Generator version: 7.12.0")
interface CoordinatorApiDelegate {

    fun getRequest(): Optional<NativeWebRequest> = Optional.empty()

    fun createGroup(createGroupDTO: CreateGroupDTO): ResponseEntity<GroupInfoDTO> {
        getRequest().ifPresent { request ->
            for (mediaType in MediaType.parseMediaTypes(request.getHeader("Accept"))) {
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"id\" : \"c78ae4ac-b25a-4d2d-b4a6-c2b8fc3a113a\",  \"name\" : \"Photo group Berlin\",  \"description\" : \"Joint captures in Berlin.\",  \"createdBy\" : \"f84a3c79-6fda-42e0-9d91-9f1bc0e56f74\",  \"createdAt\" : 1719225600000,  \"memberCount\" : 7}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
            }
        }
        return ResponseEntity(HttpStatus.NOT_IMPLEMENTED)

    }


    fun getCurrentGroup(): ResponseEntity<GroupInfoDTO> {
        getRequest().ifPresent { request ->
            for (mediaType in MediaType.parseMediaTypes(request.getHeader("Accept"))) {
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"id\" : \"c78ae4ac-b25a-4d2d-b4a6-c2b8fc3a113a\",  \"name\" : \"Photo group Berlin\",  \"description\" : \"Joint captures in Berlin.\",  \"createdBy\" : \"f84a3c79-6fda-42e0-9d91-9f1bc0e56f74\",  \"createdAt\" : 1719225600000,  \"memberCount\" : 7}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
            }
        }
        return ResponseEntity(HttpStatus.NOT_IMPLEMENTED)

    }


    fun getGroupById(groupId: java.util.UUID): ResponseEntity<GroupInfoDTO> {
        getRequest().ifPresent { request ->
            for (mediaType in MediaType.parseMediaTypes(request.getHeader("Accept"))) {
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"id\" : \"c78ae4ac-b25a-4d2d-b4a6-c2b8fc3a113a\",  \"name\" : \"Photo group Berlin\",  \"description\" : \"Joint captures in Berlin.\",  \"createdBy\" : \"f84a3c79-6fda-42e0-9d91-9f1bc0e56f74\",  \"createdAt\" : 1719225600000,  \"memberCount\" : 7}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
            }
        }
        return ResponseEntity(HttpStatus.NOT_IMPLEMENTED)

    }


    fun joinGroup(groupId: java.util.UUID): ResponseEntity<GroupInfoDTO> {
        getRequest().ifPresent { request ->
            for (mediaType in MediaType.parseMediaTypes(request.getHeader("Accept"))) {
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"id\" : \"c78ae4ac-b25a-4d2d-b4a6-c2b8fc3a113a\",  \"name\" : \"Photo group Berlin\",  \"description\" : \"Joint captures in Berlin.\",  \"createdBy\" : \"f84a3c79-6fda-42e0-9d91-9f1bc0e56f74\",  \"createdAt\" : 1719225600000,  \"memberCount\" : 7}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
            }
        }
        return ResponseEntity(HttpStatus.NOT_IMPLEMENTED)

    }


    fun leaveGroup(): ResponseEntity<Unit> {
        getRequest().ifPresent { request ->
            for (mediaType in MediaType.parseMediaTypes(request.getHeader("Accept"))) {
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
            }
        }
        return ResponseEntity(HttpStatus.NOT_IMPLEMENTED)

    }


    fun triggerPhoto(): ResponseEntity<Unit> {
        getRequest().ifPresent { request ->
            for (mediaType in MediaType.parseMediaTypes(request.getHeader("Accept"))) {
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
                if (mediaType.isCompatibleWith(MediaType.valueOf("application/json"))) {
                    ApiUtil.setExampleResponse(request, "application/json", "{  \"code\" : 400,  \"error\" : \"Invalid file format. Only JPEG and PNG are allowed.\"}")
                    break
                }
            }
        }
        return ResponseEntity(HttpStatus.NOT_IMPLEMENTED)

    }

}
