/*
 * Copyright (c) 2025-2026, WSO2 LLC. (https://www.wso2.com) All Rights Reserved.
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package org.wso2.carbon.identity.flow.execution.engine;

import org.wso2.carbon.identity.flow.mgt.Constants.OrganizationInputs;

/**
 * Constants for the graph executor.
 */
public class Constants {

    // Constants for node status.
    public static final String STATUS_COMPLETE = "COMPLETE";
    public static final String STATUS_INCOMPLETE = "INCOMPLETE";
    public static final String STATUS_PROMPT_ONLY = "PROMPT_ONLY";
    // Constants for user attributes.
    public static final String CLAIM_URI_PREFIX = "http://wso2.org/claims/";
    // Constants for organization details collected during a flow, as flow management defines them.
    public static final String IDENTIFIER_TYPE_CONFIG = OrganizationInputs.IDENTIFIER_TYPE;
    public static final String ORGANIZATION_IDENTIFIER_TYPE = OrganizationInputs.ORGANIZATION_IDENTIFIER_TYPE;
    public static final String ORG_NAME_KEY = OrganizationInputs.ORGANIZATION_NAME;
    public static final String ORG_HANDLE_KEY = OrganizationInputs.ORGANIZATION_HANDLE;
    public static final String ORG_DESCRIPTION_KEY = OrganizationInputs.ORGANIZATION_DESCRIPTION;
    public static final String USERNAME_CLAIM_URI = "http://wso2.org/claims/username";
    public static final String DOB_CLAIM_URI = "http://wso2.org/claims/dob";
    public static final String PASSWORD_KEY = "password";
    public static final String CONSENT_KEY = "consent";
    public static final String PREFERENCE_KEY = "preference";
    public static final String ANONYMOUS_PROFILE_TRACKER = "anonymous_profile_tracker";
    // Constants for DataDTO parameters.
    public static final String REDIRECT_URL = "redirectUrl";
    public static final String VALIDATIONS = "validations";
    public static final String IDENTIFIER = "identifier";
    public static final String REQUIRED = "required";
    public static final String ERROR = "error";
    public static final String WEBAUTHN_DATA = "webAuthnData";
    public static final String OTFI = "OTFI";
    // Holds an OTFIRetention naming the executor that keeps the one time flow id across requests.
    public static final String RETAIN_OTFI = "RETAIN_OTFI";
    // Poll data added to the step that starts polling.
    public static final String POLL_TOKEN = "pollToken";
    public static final String POLL_INTERVAL = "pollInterval";
    public static final String POLL_EXPIRES_IN = "expiresIn";
    // How long a polling entry is valid, and how often its client polls.
    public static final long POLL_VALIDITY_SECONDS = 180L;
    public static final long POLL_INTERVAL_SECONDS = 3L;
    // Node executor metadata key naming the executor phase the node runs.
    public static final String PHASE = "phase";

    public static final String USER_ASSERTION_EXPIRY_PROPERTY = "FlowExecution.UserAssertion.ExpiryTime";
    // Tenant where the flow provisioned the user, when it differs from the tenant running the flow.
    public static final String PROVISIONED_TENANT_DOMAIN = "provisionedTenantDomain";
    // CommonAuth URL of the organization the flow provisioned the user in, sent to the browser for auto login.
    public static final String ORGANIZATION_AUTO_LOGIN_URL = "organizationLoginUrl";

    // Constants related for OTP field length handling.
    public static final String OTP_LENGTH = "otpLength";
    public static final String OTP_VARIANT = "OTP";
    public static final String LENGTH_CONFIG = "length";

    public static final String DEFAULT_ACTION = "DEFAULT_ACTION";

    public static final String IS_USERNAME_VALIDATION_ENABLED = "InputValidation.Username.Enabled";
    public static final String USERNAME_REGEX_VIOLATION_ERROR_MSG = "UsernameJavaRegExViolationErrorMsg";

    private Constants() {

    }

    /**
     * Enum for error messages.
     */
    public enum ErrorMessages {

        // Server errors.
        ERROR_CODE_FLOW_NOT_FOUND("65001",
                "Flow not defined.",
                "%s flow is not defined for tenant: %s"),
        ERROR_CODE_FIRST_NODE_NOT_FOUND("65002",
                "First node not found.",
                "First node not found in the %s flow: %s of tenant: %s"),
        ERROR_CODE_UNSUPPORTED_NODE("65003",
                "Unsupported node type.",
                "Unsupported node type %s found in the %s flow: %s of tenant: %s"),
        ERROR_CODE_EXECUTOR_NOT_FOUND("65004",
                "Executor data not found.",
                "Executor data not found in %s flow: %s of tenant: %s"),
        ERROR_CODE_UNSUPPORTED_EXECUTOR("65005",
                "Unsupported executor type.",
                "Unsupported executor type %s found in the %s flow: %s of tenant: %s"),
        ERROR_CODE_UNSUPPORTED_EXECUTOR_STATUS("65006",
                "Unsupported executor status.",
                "Unsupported executor status %s."),
        ERROR_CODE_TENANT_RESOLVE_FAILURE("65007",
                "Error while resolving tenant id.",
                "Unexpected server error occurs while resolving tenant id for the given " +
                        "tenant domain: %s"),
        ERROR_CODE_USER_ONBOARD_FAILURE("65008",
                "Error while onboarding user.",
                "Error occurred while onboarding user: %s in the request of flow id: %s"),
        ERROR_CODE_USERSTORE_MANAGER_FAILURE("65009",
                "Error while loading the userstore manager.",
                "Error occurred loading the userstore manager of tenant: %s while serving the" +
                        " %s request of flow id: %s."),
        ERROR_CODE_GET_DEFAULT_FLOW_FAILURE("65010",
                "Error while loading the default flow.",
                "Error occurred loading the default %s flow of tenant: %s."),
        ERROR_CODE_GET_IDP_CONFIG_FAILURE("65011",
                "Error while loading identity provider configurations.",
                "Error occurred loading the configurations of identity provider: %s " +
                        "of tenant: %s."),
        ERROR_CODE_GET_INPUT_VALIDATION_CONFIG_FAILURE("65012",
                "Error while loading input validation configurations.",
                "Error occurred loading the input validation configurations of tenant: %s."),
        ERROR_CODE_EXECUTOR_FAILURE("65013",
                "An error occurred during executor processing.",
                "%s"),
        ERROR_CODE_REDIRECTION_URL_NOT_FOUND("65014",
                "Redirection URL not found.",
                "Error occurred while resolving the redirection URL."),
        ERROR_CODE_CAPTCHA_VERIFICATION_FAILURE("65015",
                "Error occurred during captcha verification.",
                "Error occurred while verifying the captcha for the %s request of flow id: %s."),
        ERROR_CODE_GET_APP_CONFIG_FAILURE("65016",
                "Error while loading application configurations.",
                "Error occurred loading the configurations of application: %s of tenant: %s."),
        ERROR_CODE_RESOLVE_DEFAULT_CALLBACK_FAILURE("65017",
                "Error while resolving default callback URL.",
                "Error occurred while resolving the default callback URL for the " +
                        "%s request in tenant: %s."),
        ERROR_CODE_WEBAUTHN_DATA_NOT_FOUND("65018",
                "WebAuthn data not found.",
                "Error occurred while resolving WebAuthn data."),
        ERROR_CODE_REQUIRED_DATA_NOT_FOUND("65019",
                "Required data not found.",
                "Error occurred while resolving required data."),
        ERROR_CODE_NODE_RESPONSE_PROCESSING_FAILURE("65020",
                "Error while processing node response.",
                "Error occurred while processing the node response."),
        ERROR_CODE_LISTENER_FAILURE("65021",
                "Error while executing flow execution listener.",
                "Error occurred while executing the flow execution listener: %s for the %s " +
                        "request of flow id: %s."),
        ERROR_CODE_AUTHENTICATION_ASSERTION_GENERATION_FAILURE("65022",
                "Error while generating authentication assertion.",
                "Error occurred while generating the authentication assertion for the flow id: %s."),
        ERROR_CODE_FLOW_USER_NOT_FOUND("65023",
                "Flow user not found.",
                "Flow user not found in the flow execution context for the flow id: %s."),
        ERROR_CODE_FLOW_CONTEXT_STORE_FAILURE("65024",
                "Error while storing flow context.",
                "Error occurred while storing the flow context for the flow id: %s."),
        ERROR_CODE_FLOW_CONTEXT_UPDATE_FAILURE("65025",
                "Error while updating flow context.",
                "Error occurred while updating the flow context for the flow id: %s."),
        ERROR_CODE_FLOW_CONTEXT_RETRIEVAL_FAILURE("65026",
                "Error while retrieving flow context.",
                "Error occurred while retrieving the flow context for the flow id: %s."),
        ERROR_CODE_FLOW_CONTEXT_DELETION_FAILURE("65027",
                "Error while deleting flow context.",
                "Error occurred while deleting the flow context for the flow id: %s."),
        ERROR_CODE_FLOW_CONTEXT_CLEANUP_FAILURE("65028",
                "Error while cleaning up expired flow contexts.",
                "Error occurred while cleaning up expired flow contexts."),
        ERROR_CODE_TENANT_RESOLVE_FROM_ORGANIZATION_FAILURE("65029",
                "Error while resolving tenant domain.",
                "Error occurred while resolving the tenant domain from the organization id: %s."),
        ERROR_CODE_TENANT_ID_RETRIEVE_FAILURE("65030",
                "Error while retrieving tenant ID.",
                "Error occurred while retrieving the tenant ID for the resolved tenant domain."),
        ERROR_CODE_CLAIM_META_DATA_NOT_FOUND("65031",
                "Claim metadata not found.",
                "Claim metadata not found for claim URI: %s in tenant: %s."),
        ERROR_CODE_GET_CLAIM_META_DATA_FAILURE("65032",
                "Error while loading claim metadata.",
                "Error occurred loading the claim metadata for tenant: %s."),
        ERROR_CODE_POLICY_CONSENT_FAILURE("65033",
                "Error occurred during policy consent processing.",
                "Error occurred while processing policy consent for the %s request of flow id: %s."),
        ERROR_CODE_INFLOW_EXTENSION_ERROR("65034",
                "Error occurred while invoking the flow extension.",
                "Error occurred while invoking the flow extension."),
        ERROR_CODE_ORGANIZATION_VALIDATION_FAILURE("65035",
                "Error while validating organization details.",
                "Error occurred while validating the organization details of tenant: %s."),
        ERROR_CODE_BRANCH_EVALUATION_FAILURE("65036",
                "Error while evaluating a decision.",
                "The branch %s of the decision step %s could not be evaluated in the %s flow of tenant: %s."),
        ERROR_CODE_CONDITIONAL_BRANCHING_DISABLED("65037",
                "Conditional branching is not enabled.",
                "The decision step %s in the %s flow of tenant: %s cannot run because conditional branching is not "
                        + "enabled on this server."),
        ERROR_CODE_FLOW_POLLING_FAILURE("65038",
                "Error while handling the polling entry.",
                "Error occurred while handling the polling entry of the flow."),
        ERROR_CODE_RETAINED_OTFI_NOT_FOUND("65039",
                "One time flow id not found.",
                "The executor: %s retained the one time flow id of the flow: %s without setting one."),

        // Client errors.
        ERROR_CODE_INVALID_FLOW_ID("60001",
                "Invalid or expired flow id.",
                "The given flow id: %s is invalid or expired."),
        ERROR_CODE_USERNAME_NOT_PROVIDED("60002",
                "Username not provided.",
                "Username is not provided in the %s request of flow id: %s"),
        ERROR_CODE_USERNAME_ALREADY_EXISTS("60003",
                "Username already exists.",
                "The provided username already exists in the tenant: %s"),
        ERROR_CODE_UNDEFINED_FLOW_ID("60004",
                "Flow id is not defined.",
                "The flow id is not defined in the request."),
        ERROR_CODE_INVALID_USERNAME("60005",
                "Invalid username.",
                "The given username: %s must be an email address."),
        ERROR_CODE_FLOW_FAILURE("60006",
                "Flow execution error occurred.",
                "%s"),
        ERROR_CODE_REQUEST_PROCESSING_FAILURE("60007",
                "Error while processing the request.",
                "%s"),
        ERROR_CODE_INVALID_USER_INPUT("60008",
                "Invalid user inputs.",
                "Invalid user inputs provided for the %s request."),
        ERROR_CODE_INVALID_ACTION_ID("60009",
                "Invalid action id.",
                "The provided action id: %s is invalid."),
        ERROR_CODE_INVALID_CAPTCHA("60010",
                "Invalid captcha provided.",
                "Invalid captcha provided in the %s request of flow id: %s."),
        ERROR_CODE_FLOW_TYPE_NOT_PROVIDED("60011",
                "Flow type is not provided.",
                "Flow type not provided in the request."),
        ERROR_CODE_PRE_UPDATE_PASSWORD_ACTION_VALIDATION_FAILURE("60012",
                "%s",
                "%s"),
        ERROR_CODE_CLAIM_UNIQUENESS_VALIDATION_FAILED("60013",
                "The user claim value must be unique.",
                "The value provided for %s is already in use. Please provide a different value."),
        ERROR_CODE_CLAIM_REGEX_VALIDATION_FAILED("60014",
                "The value for %s does not match the required format.",
                "The value provided for %s does not match the required format."),
        ERROR_CODE_USERNAME_FORMAT_VALIDATION_FAILED("60015",
                "Username does not meet the required format.",
                "The provided username: %s does not meet the configured format requirements."),
        ERROR_CODE_PASSWORD_FORMAT_VALIDATION_FAILED("60016",
                "Password does not meet the required format.",
                "The provided password does not meet the configured format requirements."),
        ERROR_CODE_INFLOW_EXTENSION_FAILURE("60017",
                "Flow extension execution failed.",
                "Something went wrong while executing the flow extension. Please try again."),
        ERROR_CODE_CLAIM_FUTURE_DATE_NOT_ALLOWED("60018",
                "Cannot be a future date.",
                "The value provided for %s cannot be a future date."),
        ERROR_CODE_CLAIM_INVALID_DATE("60019",
                "Must be a valid date in the format YYYY-MM-DD.",
                "The value provided for %s is not an existing calendar date."),
        ERROR_CODE_INVALID_ORGANIZATION_NAME("60020",
                "Invalid organization name.",
                "The provided organization name is invalid."),
        ERROR_CODE_ORGANIZATION_NAME_CONTAINS_HTML_CONTENT("60021",
                "Organization name contains HTML content.",
                "The provided organization name contains HTML content."),
        ERROR_CODE_RESERVED_ORGANIZATION_NAME("60022",
                "Organization name is reserved.",
                "The provided organization name: %s is reserved."),
        ERROR_CODE_ORGANIZATION_NAME_ALREADY_EXISTS("60023",
                "Organization name already exists.",
                "An organization with the provided name: %s already exists."),
        ERROR_CODE_ORGANIZATION_HANDLE_ALREADY_EXISTS("60024",
                "Organization handle already exists.",
                "An organization with the provided handle: %s already exists."),
        ERROR_CODE_STEP_NOT_ALLOWED_FOR_RETAINED_OTFI("60025",
                "Not allowed to execute the current step.",
                "The current step cannot be executed with the given flow id.")
        ;

        private static final String ERROR_PREFIX = "FE";
        private final String code;
        private final String message;
        private final String description;

        ErrorMessages(String code, String message, String description) {

            this.code = ERROR_PREFIX + "-" + code;
            this.message = message;
            this.description = description;
        }

        public String getCode() {

            return code;
        }

        public String getMessage() {

            return message;
        }

        public String getDescription() {

            return description;
        }

        @Override
        public String toString() {

            return code + ":" + message;
        }
    }

    /**
     * Constants for executor status.
     */
    public static class ExecutorStatus {

        public static final String STATUS_USER_INPUT_REQUIRED = "USER_INPUT_REQUIRED";
        public static final String STATUS_EXTERNAL_REDIRECTION = "EXTERNAL_REDIRECTION";
        public static final String STATUS_WEBAUTHN = "WEBAUTHN";
        public static final String STATUS_COMPLETE = "COMPLETE";
        public static final String STATUS_RETRY = "RETRY";
        public static final String STATUS_ERROR = "ERROR";
        public static final String STATUS_USER_ERROR = "USER_ERROR";
        public static final String STATUS_CLIENT_INPUT_REQUIRED = "CLIENT_INPUT_REQUIRED";
        public static final String STATUS_POLL = "POLL";

        private ExecutorStatus() {

        }
    }

    public static class SQLConstants {

        private SQLConstants() {

        }

        public static final String FLOW_STATE_JSON = "FLOW_STATE_JSON";

        public static final String INSERT_CONTEXT_SQL = "INSERT INTO IDN_FLOW_CONTEXT_STORE " +
                "(ID, TENANT_ID, FLOW_TYPE, CREATED_AT, EXPIRES_AT, FLOW_STATE_JSON) VALUES (?, ?, ?, ?, ?, ?)";
        public static final String UPDATE_CONTEXT_SQL = "UPDATE IDN_FLOW_CONTEXT_STORE SET FLOW_STATE_JSON = ? WHERE" +
                " ID = ? AND TENANT_ID = ?";
        public static final String SELECT_CONTEXT_SQL = "SELECT FLOW_STATE_JSON FROM IDN_FLOW_CONTEXT_STORE WHERE ID = ?" +
                " AND TENANT_ID = ? AND EXPIRES_AT > ?";
        public static final String DELETE_CONTEXT_SQL = "DELETE FROM IDN_FLOW_CONTEXT_STORE WHERE ID = ?";
        public static final String SELECT_POLL_ENTRY_SQL = "SELECT FLOW_STATE_JSON FROM IDN_FLOW_CONTEXT_STORE WHERE " +
                "ID = ? AND TENANT_ID = ? AND FLOW_TYPE = ? AND EXPIRES_AT > ?";
        public static final String UPDATE_POLL_ENTRY_SQL = "UPDATE IDN_FLOW_CONTEXT_STORE SET FLOW_STATE_JSON = ? " +
                "WHERE ID = ? AND TENANT_ID = ? AND FLOW_TYPE = ?";
        public static final String DELETE_POLL_ENTRY_SQL = "DELETE FROM IDN_FLOW_CONTEXT_STORE WHERE ID = ? AND " +
                "TENANT_ID = ? AND FLOW_TYPE = ?";
    }

    public static class FlowExecutionConfigs {

        private FlowExecutionConfigs() {

        }

        public static final String FLOW_EXECUTION_PROPERTY = "FlowExecution";
        public static final String DEFAULT_TTL_PROPERTY = "FlowExecution.DefaultTTL";
        public static final String REGISTRATION_DEFAULT_USER_STORE_PROPERTY =
                "FlowExecution.Registration.DefaultUserStore";
        public static final String FLOW_TYPE_TTL_CONFIG_KEY_PREFIX = "FlowTypeTTLs";
        public static final String FLOW_TYPE_TTL_CONFIG_KEY = "FlowTypeTTL";
        public static final String FLOW_TYPE_ATTRIBUTE = "type";
    }
}
