package com.bidflow.bid;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/** Transforma o desenho da arquitetura em regra: um import no lugar errado quebra a build. */
@AnalyzeClasses(packages = "com.bidflow.bid", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule oDominioSoConheceOProprioDominio = classes()
            .that().resideInAPackage("..bid.domain..")
            .should().onlyDependOnClassesThat().resideInAnyPackage("java..", "..bid.domain..");

    /** O slf4j é a exceção: é só uma interface de log, e trocar a implementação não toca no núcleo. */
    @ArchTest
    static final ArchRule aAplicacaoNaoConheceOsAdaptadores = classes()
            .that().resideInAPackage("..bid.application..")
            .should().onlyDependOnClassesThat()
            .resideInAnyPackage("java..", "org.slf4j..", "..bid.domain..", "..bid.application..");

    @ArchTest
    static final ArchRule aWebSoEntraPelasPortas = noClasses()
            .that().resideInAPackage("..infrastructure.web..")
            .should().dependOnClassesThat()
            .resideInAnyPackage("..application.service..", "..application.port.out..",
                    "..infrastructure.persistence..", "..infrastructure.messaging..", "..infrastructure.auction..");
}
