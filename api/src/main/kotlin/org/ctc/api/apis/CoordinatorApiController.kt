package org.ctc.api.apis

import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.RequestMapping
import java.util.Optional

@jakarta.annotation.Generated(value = ["org.openapitools.codegen.languages.KotlinSpringServerCodegen"], comments = "Generator version: 7.12.0")
@Controller
@RequestMapping("\${openapi.Collaborative Trusted Camera API.base-path:}")
class CoordinatorApiController(
        delegate: CoordinatorApiDelegate?
) : CoordinatorApi {
    private lateinit var delegate: CoordinatorApiDelegate

    init {
        this.delegate = Optional.ofNullable(delegate).orElse(object : CoordinatorApiDelegate {})
    }

    override fun getDelegate(): CoordinatorApiDelegate = delegate
}
