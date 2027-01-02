package org.ctc.api.error.exceptions

open class GroupException(code: Int, message: String) : DomainException(code, message)

class GroupNameEmptyException : GroupException(101, "Group name must not be empty")
class GroupDescriptionEmptyException : GroupException(102, "Description must not be empty")
class GroupLocationEmptyException : GroupException(103, "Location must not be empty")
class GroupNotFoundException : GroupException(104, "Group not found")
class NoGroupAssignedException : GroupException(105, "You are not in a group")
class CaptureAlreadyRunningException : GroupException(106, "A capture is already running")
class GroupNameTooLongException : GroupException(108, "Group name is too long")
class NoSynchronizedPhoneException : GroupException(107, "No phone of the group is synchronized with the server yet. Try again in a few seconds.")
