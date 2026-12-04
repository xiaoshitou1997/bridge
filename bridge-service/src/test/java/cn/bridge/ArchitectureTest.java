package cn.bridge;

import java.util.Set;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import jakarta.annotation.Resource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;

import java.text.SimpleDateFormat;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

@AnalyzeClasses(packages = "cn.bridge", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String JACKSON_CONFIG = "cn.bridge.common.config.JacksonConfig";
    private static final Set<String> MAPPER_OWNERS = Set.of(
            "tools.jackson.databind.ObjectMapper",
            "tools.jackson.databind.json.JsonMapper");
    private static final Set<String> SUB2API_WIRE_TYPES = Set.of(
            "cn.bridge.service.integration.sub2api.Sub2ApiResult",
            "cn.bridge.service.integration.sub2api.LoginResponse",
            "cn.bridge.service.integration.sub2api.SearchUsersResponse",
            "cn.bridge.service.integration.sub2api.UserItem",
            "cn.bridge.service.integration.sub2api.KeyItem",
            "cn.bridge.service.integration.sub2api.ListKeysResponse",
            "cn.bridge.service.integration.sub2api.KeyStatusEnum");
    private static final Set<String> LOGTO_WIRE_TYPES = Set.of(
            "cn.bridge.service.integration.logto.CreateTokenResponse",
            "cn.bridge.service.integration.logto.UserItem");

    @ArchTest
    static final ArchRule commonFirstLevelPackagesAreClosed = noClasses()
            .that().resideInAPackage("cn.bridge.common..")
            .should(resideOutsideClosedFirstLevelPackages("cn.bridge.common",
                    Set.of("config", "error", "i18n", "util", "web")));

    @ArchTest
    static final ArchRule serviceFirstLevelPackagesAreClosed = noClasses()
            .that().resideInAPackage("cn.bridge.service..")
            .should(resideOutsideClosedFirstLevelPackages("cn.bridge.service",
                    Set.of("config", "controller", "service", "integration")));

    @ArchTest
    static final ArchRule sub2apiWireTypesStayInsideTheirPackage = noClasses()
            .that().resideOutsideOfPackage("cn.bridge.service.integration.sub2api")
            .should().dependOnClassesThat(new DescribedPredicate<JavaClass>("sub2api wire types") {
                @Override
                public boolean test(JavaClass dependency) {
                    return SUB2API_WIRE_TYPES.contains(dependency.getName());
                }
            });

    @ArchTest
    static final ArchRule logtoWireTypesStayInsideTheirPackage = noClasses()
            .that().resideOutsideOfPackage("cn.bridge.service.integration.logto")
            .should().dependOnClassesThat(new DescribedPredicate<JavaClass>("logto wire types") {
                @Override
                public boolean test(JavaClass dependency) {
                    return LOGTO_WIRE_TYPES.contains(dependency.getName());
                }
            });

    @ArchTest
    static final ArchRule jsonMapperIsDeclaredOnlyInJacksonConfig = noClasses()
            .that().resideInAPackage("cn.bridge..")
            .and().doNotHaveFullyQualifiedName(JACKSON_CONFIG)
            .should().callCodeUnitWhere(
                    new DescribedPredicate<JavaCall<?>>("ObjectMapper or JsonMapper construction") {
                        @Override
                        public boolean test(JavaCall<?> call) {
                            return MAPPER_OWNERS.contains(call.getOwner().getName())
                                    && (call.getTarget().getName().equals("<init>")
                                            || call.getName().equals("builder"));
                        }
                    });

    @ArchTest
    static final ArchRule noFieldInjection = noFields()
            .should().beAnnotatedWith(Autowired.class)
            .orShould().beAnnotatedWith(Resource.class)
            .orShould().beAnnotatedWith(Value.class);

    @ArchTest
    static final ArchRule builderAnnotationIsBanned = noClasses()
            .should().beAnnotatedWith("lombok.Builder");

    @ArchTest
    static final ArchRule executorsFactoriesAreBanned = noClasses()
            .should().dependOnClassesThat().haveFullyQualifiedName("java.util.concurrent.Executors");

    @ArchTest
    static final ArchRule simpleDateFormatIsNeverStatic = noFields()
            .that().haveRawType(SimpleDateFormat.class)
            .should().beStatic()
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule scheduledMethodsLiveInJobs = methods()
            .that().areAnnotatedWith(Scheduled.class)
            .should().beDeclaredInClassesThat().haveSimpleNameEndingWith("Job")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule transactionsStayInServices = noMethods()
            .that().areAnnotatedWith("org.springframework.transaction.annotation.Transactional")
            .should().beDeclaredInClassesThat().resideOutsideOfPackage("cn.bridge.service.service..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule carrierSuffixesLiveInCarrierOrIntegrationPackages = classes()
            .that().haveSimpleNameEndingWith("Request")
            .or().haveSimpleNameEndingWith("Response")
            .or().haveSimpleNameEndingWith("Row")
            .should().resideInAnyPackage("..request..", "..response..", "..integration..");

    @ArchTest
    static final ArchRule jdbcTemplateIsBanned = noClasses()
            .should().dependOnClassesThat().haveFullyQualifiedName("org.springframework.jdbc.core.JdbcTemplate");

    private static ArchCondition<JavaClass> resideOutsideClosedFirstLevelPackages(String rootPackage,
                                                                                  Set<String> allowed) {
        String description = "reside in closed first-level packages %s of %s".formatted(allowed, rootPackage);
        return new ArchCondition<>(description) {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                String packageName = javaClass.getPackageName();
                String rest = packageName.equals(rootPackage)
                        ? ""
                        : packageName.length() > rootPackage.length()
                                ? packageName.substring(rootPackage.length() + 1)
                                : null;
                if (rest == null) {
                    return;
                }
                String firstSegment = rest.isEmpty() ? "" : rest.split("\\.")[0];
                if (!rest.isEmpty() && !allowed.contains(firstSegment)) {
                    events.add(SimpleConditionEvent.violated(javaClass,
                            javaClass.getName() + " resides outside closed first-level packages "
                                    + allowed + " of " + rootPackage));
                }
            }
        };
    }
}
