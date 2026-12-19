package com.k9x.domain.exceptions;

import com.k9x.domain.exceptions.error.ErrorEnum;

/**
 * The caller is authenticated but may not do this: a 403, unlike {@link UnauthorizedResourceException}'s 401,
 * which tells a client its token is no good and sends it back to log in.
 */
public class ForbiddenResourceException extends DomainException {

    public ForbiddenResourceException() {
        super(ErrorEnum.FORBIDDEN_RESOURCE_ERROR);
    }
}
