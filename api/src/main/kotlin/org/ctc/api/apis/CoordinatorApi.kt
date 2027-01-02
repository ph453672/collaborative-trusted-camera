package org.ctc.api.apis

import org.ctc.api.models.CreateGroupDTO
import org.ctc.api.models.ErrorResponseDTO
import org.ctc.api.models.GroupInfoDTO
import io.swagger.v3.oas.annotations.*
import io.swagger.v3.oas.annotations.enums.*
import io.swagger.v3.oas.annotations.media.*
import io.swagger.v3.oas.annotations.responses.*
import io.swagger.v3.oas.annotations.security.*
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity

import org.springframework.web.bind.annotation.*
import org.springframework.validation.annotation.Validated
import org.springframework.web.context.request.NativeWebRequest
import org.springframework.beans.factory.annotation.Autowired

import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import jakarta.validation.Valid

import kotlin.collections.List
import kotlin.collections.Map

@RestController
@Validated
interface CoordinatorApi {

    fun getDelegate(): CoordinatorApiDelegate = object: CoordinatorApiDelegate {}

    @Operation(
        tags = ["Coordinator",],
        summary = "Create a new group",
        operationId = "createGroup",
        description = """""",
        responses = [
            ApiResponse(responseCode = "201", description = "Group created", content = [Content(schema = Schema(implementation = GroupInfoDTO::class))]),
            ApiResponse(responseCode = "400", description = "Invalid request", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "401", description = "Not authenticated", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))])
        ],
        security = [ SecurityRequirement(name = "cc_auth", scopes = [ "user" ]) ]
    )
    @RequestMapping(
            method = [RequestMethod.POST],
            value = ["/api/group"],
            produces = ["application/json"],
            consumes = ["application/json"]
    )
    fun createGroup(@Parameter(description = "", required = true) @Valid @RequestBody createGroupDTO: CreateGroupDTO): ResponseEntity<GroupInfoDTO> {
        return getDelegate().createGroup(createGroupDTO)
    }

    @Operation(
        tags = ["Coordinator",],
        summary = "Get the current group",
        operationId = "getCurrentGroup",
        description = """""",
        responses = [
            ApiResponse(responseCode = "200", description = "Current group", content = [Content(schema = Schema(implementation = GroupInfoDTO::class))]),
            ApiResponse(responseCode = "401", description = "Not authenticated", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "404", description = "Not in a group", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))])
        ],
        security = [ SecurityRequirement(name = "cc_auth", scopes = [ "user" ]) ]
    )
    @RequestMapping(
            method = [RequestMethod.GET],
            value = ["/api/group"],
            produces = ["application/json"]
    )
    fun getCurrentGroup(): ResponseEntity<GroupInfoDTO> {
        return getDelegate().getCurrentGroup()
    }

    @Operation(
        tags = ["Coordinator",],
        summary = "Get a group",
        operationId = "getGroupById",
        description = """""",
        responses = [
            ApiResponse(responseCode = "200", description = "Group details", content = [Content(schema = Schema(implementation = GroupInfoDTO::class))]),
            ApiResponse(responseCode = "401", description = "Not authenticated", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "404", description = "Group not found", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))])
        ],
        security = [ SecurityRequirement(name = "cc_auth", scopes = [ "user" ]) ]
    )
    @RequestMapping(
            method = [RequestMethod.GET],
            value = ["/api/group/{groupId}"],
            produces = ["application/json"]
    )
    fun getGroupById(@Parameter(description = "", required = true) @PathVariable("groupId") groupId: java.util.UUID): ResponseEntity<GroupInfoDTO> {
        return getDelegate().getGroupById(groupId)
    }

    @Operation(
        tags = ["Coordinator",],
        summary = "Join a group",
        operationId = "joinGroup",
        description = """""",
        responses = [
            ApiResponse(responseCode = "200", description = "Joined the group", content = [Content(schema = Schema(implementation = GroupInfoDTO::class))]),
            ApiResponse(responseCode = "401", description = "Not authenticated", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "404", description = "Group not found", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))])
        ],
        security = [ SecurityRequirement(name = "cc_auth", scopes = [ "user" ]) ]
    )
    @RequestMapping(
            method = [RequestMethod.POST],
            value = ["/api/group/{groupId}"],
            produces = ["application/json"]
    )
    fun joinGroup(@Parameter(description = "", required = true) @PathVariable("groupId") groupId: java.util.UUID): ResponseEntity<GroupInfoDTO> {
        return getDelegate().joinGroup(groupId)
    }

    @Operation(
        tags = ["Coordinator",],
        summary = "Leave the group",
        operationId = "leaveGroup",
        description = """""",
        responses = [
            ApiResponse(responseCode = "204", description = "Left the group"),
            ApiResponse(responseCode = "401", description = "Not authenticated", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "404", description = "Group not found or not a member", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))])
        ],
        security = [ SecurityRequirement(name = "cc_auth", scopes = [ "user" ]) ]
    )
    @RequestMapping(
            method = [RequestMethod.DELETE],
            value = ["/api/group/leave"],
            produces = ["application/json"]
    )
    fun leaveGroup(): ResponseEntity<Unit> {
        return getDelegate().leaveGroup()
    }

    @Operation(
        tags = ["Coordinator",],
        summary = "Trigger a photo on all phones of the group",
        operationId = "triggerPhoto",
        description = """Sends the capture command to all connected devices of the group over WebSocket""",
        responses = [
            ApiResponse(responseCode = "204", description = "Trigger sent to all devices"),
            ApiResponse(responseCode = "401", description = "Not authenticated", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))]),
            ApiResponse(responseCode = "404", description = "Group not found", content = [Content(schema = Schema(implementation = ErrorResponseDTO::class))])
        ],
        security = [ SecurityRequirement(name = "cc_auth", scopes = [ "user" ]) ]
    )
    @RequestMapping(
            method = [RequestMethod.POST],
            value = ["/api/group/capture"],
            produces = ["application/json"]
    )
    fun triggerPhoto(): ResponseEntity<Unit> {
        return getDelegate().triggerPhoto()
    }
}
