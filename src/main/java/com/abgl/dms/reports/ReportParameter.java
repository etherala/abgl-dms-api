package com.abgl.dms.reports;

public record ReportParameter(
        String parameterCode,
        String parameterName,
        String jasperParameterName,
        String dataType,
        String componentType,
        boolean mandatory,
        String defaultValue,
        String lovSourceType,
        String lovSourceCode,
        String placeholder,
        String helpText,
        int displayOrder,
        boolean visible,
        boolean enabled,
        boolean allowMultiple,
        String validationExpression,
        String minValue,
        String maxValue,
        String dependsOnParameter,
        String apiServiceEndpoint
) {}
