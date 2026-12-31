package com.demo.cicd.common.template;

import java.util.Set;

/**
 * 内置只读变量（11 个），不可被用户变量覆盖。
 */
public final class BuiltinVariables {

    public static final String EXECUTION_ID = "EXECUTION_ID";
    public static final String BUILD_NO = "BUILD_NO";
    public static final String PIPELINE_KEY = "PIPELINE_KEY";
    public static final String ENV_CODE = "ENV_CODE";
    public static final String VERSION = "VERSION";
    public static final String IMAGE = "IMAGE";
    public static final String IMAGE_TAG = "IMAGE_TAG";
    public static final String COMMIT_SHA = "COMMIT_SHA";
    public static final String BRANCH = "BRANCH";
    public static final String WORK_DIR = "WORK_DIR";
    public static final String ARTIFACT_PATH = "ARTIFACT_PATH";

    private static final Set<String> NAMES = Set.of(
            EXECUTION_ID, BUILD_NO, PIPELINE_KEY, ENV_CODE, VERSION, IMAGE,
            IMAGE_TAG, COMMIT_SHA, BRANCH, WORK_DIR, ARTIFACT_PATH);

    private BuiltinVariables() {
    }

    public static boolean isBuiltin(String name) {
        return NAMES.contains(name);
    }
}
