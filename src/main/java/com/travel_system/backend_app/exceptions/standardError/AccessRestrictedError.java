package com.travel_system.backend_app.exceptions.standardError;


import com.travel_system.backend_app.model.dtos.ownApi.AccessRestriction;
import com.travel_system.backend_app.model.enums.AccessCategory;
import com.travel_system.backend_app.model.enums.RestrictionLevel;

import java.time.LocalDate;
import java.util.List;

public class AccessRestrictedError extends StandardError{

    private String errorCode;
    private AccessCategory category;
    private RestrictionLevel level;
    private List<AccessRestriction> restrictions;

    public AccessRestrictedError(LocalDate timeStamp, int status, String error, String path, String errorCode, AccessCategory category, RestrictionLevel level, List<AccessRestriction> restrictions) {
        super(timeStamp, status, error, path);
        this.errorCode = errorCode;
        this.category = category;
        this.level = level;
        this.restrictions = restrictions;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public AccessCategory getCategory() {
        return category;
    }

    public RestrictionLevel getLevel() {
        return level;
    }

    public List<AccessRestriction> getRestrictions() {
        return restrictions;
    }
}
