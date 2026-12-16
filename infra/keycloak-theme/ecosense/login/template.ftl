<#import "footer.ftl" as loginFooter>
<#macro brand>
    <div class="es-brand">
        <img class="es-brand__logo" src="${url.resourcesPath}/img/favicon.svg" alt="" width="28" height="28"/>
        <span class="es-brand__name">EcoSense</span>
        <span class="es-brand__sep" aria-hidden="true"></span>
        <span class="es-brand__tag">${msg("esTagline")}</span>
    </div>
</#macro>
<#macro registrationLayout bodyClass="" displayInfo=false displayMessage=true displayRequiredFields=false>
<!DOCTYPE html>
<html class="${properties.kcHtmlClass!}" lang="${lang}"<#if realm.internationalizationEnabled> dir="${(locale.rtl)?then('rtl','ltr')}"</#if>>

<head>
    <meta charset="utf-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
    <meta name="theme-color" content="#07080A" />
    <meta name="robots" content="noindex, nofollow" />
    <title>${msg("loginTitle",(realm.displayName!''))}</title>
    <link rel="icon" type="image/svg+xml" href="${url.resourcesPath}/img/favicon.svg" />
    <#if properties.styles?has_content>
        <#list properties.styles?split(' ') as style>
            <link href="${url.resourcesPath}/${style}" rel="stylesheet" />
        </#list>
    </#if>
    <#if properties.scripts?has_content>
        <#list properties.scripts?split(' ') as script>
            <script src="${url.resourcesPath}/${script}" type="text/javascript"></script>
        </#list>
    </#if>
    <script type="importmap">
        {
            "imports": {
                "rfc4648": "${url.resourcesCommonPath}/vendor/rfc4648/rfc4648.js"
            }
        }
    </script>
    <script src="${url.resourcesPath}/js/menu-button-links.js" type="module"></script>
    <#if scripts??>
        <#list scripts as script>
            <script src="${script}" type="text/javascript"></script>
        </#list>
    </#if>
    <script type="module">
        import { startSessionPolling } from "${url.resourcesPath}/js/authChecker.js";

        startSessionPolling(
            "${url.ssoLoginInOtherTabsUrl?no_esc}"
        );
    </script>
    <script type="module">
        document.addEventListener("click", (event) => {
            const link = event.target.closest("a[data-once-link]");

            if (!link) {
                return;
            }

            if (link.getAttribute("aria-disabled") === "true") {
                event.preventDefault();
                return;
            }

            const { disabledClass } = link.dataset;

            if (disabledClass) {
                link.classList.add(...disabledClass.trim().split(/\s+/));
            }

            link.setAttribute("role", "link");
            link.setAttribute("aria-disabled", "true");
        });
    </script>
    <#if authenticationSession??>
        <script type="module">
            import { checkAuthSession } from "${url.resourcesPath}/js/authChecker.js";

            checkAuthSession(
                "${authenticationSession.authSessionIdHash}"
            );
        </script>
    </#if>
</head>

<body class="${properties.kcBodyClass!}" data-page-id="login-${pageId}">
<div class="${properties.kcLoginClass!}">
    <aside class="es-hero" aria-hidden="true">
        <@brand/>
        <div class="es-hero__body">
            <p class="es-hero__headline">${msg("esHeadline")}</p>
            <p class="es-hero__lead">${msg("esLead")}</p>
            <figure class="es-chart">
                <svg viewBox="0 0 480 200" preserveAspectRatio="none" focusable="false">
                    <line class="es-chart__grid" x1="0" y1="50" x2="480" y2="50"/>
                    <line class="es-chart__grid" x1="0" y1="100" x2="480" y2="100"/>
                    <line class="es-chart__grid" x1="0" y1="150" x2="480" y2="150"/>
                    <polygon class="es-chart__band" points="300,104 340,66 400,70 480,78 480,170 400,150 340,132 300,104"/>
                    <line class="es-chart__threshold" x1="0" y1="82" x2="480" y2="82"/>
                    <polyline class="es-chart__observed" points="0,150 18,146 34,152 52,138 70,128 84,124 98,136 114,148 132,142 150,150 168,146 186,144 204,148 222,140 240,138 258,128 276,116 290,108 300,104"/>
                    <line class="es-chart__now" x1="300" y1="20" x2="300" y2="186"/>
                    <polyline class="es-chart__forecast" points="300,104 340,99 400,110 480,124"/>
                    <circle class="es-chart__point" cx="300" cy="104" r="4"/>
                    <circle class="es-chart__risk-halo" cx="340" cy="99" r="11"/>
                    <circle class="es-chart__risk" cx="340" cy="99" r="4.5"/>
                </svg>
                <figcaption class="es-legend">
                    <span><i class="es-legend__line"></i>${msg("esLegendObserved")}</span>
                    <span><i class="es-legend__line es-legend__line--dashed"></i>${msg("esLegendForecast")}</span>
                    <span><i class="es-legend__band"></i>${msg("esLegendBand")}</span>
                    <span class="es-legend__signal"><i class="es-legend__line es-legend__line--signal"></i>${msg("esLegendThreshold")}</span>
                </figcaption>
            </figure>
        </div>
        <ul class="es-hero__horizons">
            <li><span>+1 h</span></li>
            <li class="is-signal"><span>+6 h</span></li>
            <li><span>+24 h</span></li>
        </ul>
    </aside>

    <main class="es-main">
        <div class="es-main__brand"><@brand/></div>
        <div class="${properties.kcFormCardClass!}">
            <header class="${properties.kcFormHeaderClass!}">
                <#if realm.internationalizationEnabled  && locale.supported?size gt 1>
                    <div class="es-locale" id="kc-locale">
                        <div id="kc-locale-wrapper">
                            <div id="kc-locale-dropdown" class="menu-button-links es-locale__dropdown">
                                <button tabindex="1" id="kc-current-locale-link" aria-label="${msg("languages")}" aria-haspopup="true" aria-expanded="false" aria-controls="language-switch1">${locale.current}</button>
                                <ul role="menu" tabindex="-1" aria-labelledby="kc-current-locale-link" aria-activedescendant="" id="language-switch1" class="es-locale__list">
                                    <#assign i = 1>
                                    <#list locale.supported as l>
                                        <li role="none">
                                            <a role="menuitem" id="language-${i}" href="${l.url}">${l.label}</a>
                                        </li>
                                        <#assign i++>
                                    </#list>
                                </ul>
                            </div>
                        </div>
                    </div>
                </#if>
                <#if !(auth?has_content && auth.showUsername() && !auth.showResetCredentials())>
                    <h1 id="kc-page-title"><#nested "header"></h1>
                    <#if pageId == "login">
                        <p class="es-card__subtitle">${msg("esSubtitle")}</p>
                    </#if>
                <#else>
                    <#nested "show-username">
                    <div id="kc-username" class="es-username">
                        <span class="es-username__avatar" aria-hidden="true">${(auth.attemptedUsername!'?')?substring(0, 1)?upper_case}</span>
                        <label id="kc-attempted-username">${auth.attemptedUsername}</label>
                        <a id="reset-login" href="${url.loginRestartFlowUrl}" aria-label="${msg("restartLoginTooltip")}" title="${msg("restartLoginTooltip")}">
                            <i class="${properties.kcResetFlowIcon!}" aria-hidden="true"></i>
                        </a>
                    </div>
                </#if>
                <#if displayRequiredFields>
                    <p class="es-card__required"><span class="required">*</span> ${msg("requiredFields")}</p>
                </#if>
            </header>

            <div id="kc-content">
                <div id="kc-content-wrapper">
                    <#if displayMessage && message?has_content && (message.type != 'warning' || !isAppInitiatedAction??)>
                        <div class="${properties.kcAlertClass!} es-alert--${message.type}" role="alert">
                            <#if message.type = 'success'><i class="${properties.kcFeedbackSuccessIcon!}" aria-hidden="true"></i></#if>
                            <#if message.type = 'warning'><i class="${properties.kcFeedbackWarningIcon!}" aria-hidden="true"></i></#if>
                            <#if message.type = 'error'><i class="${properties.kcFeedbackErrorIcon!}" aria-hidden="true"></i></#if>
                            <#if message.type = 'info'><i class="${properties.kcFeedbackInfoIcon!}" aria-hidden="true"></i></#if>
                            <span class="${properties.kcAlertTitleClass!}">${kcSanitize(message.summary)?no_esc}</span>
                        </div>
                    </#if>

                    <#nested "form">

                    <#if auth?has_content && auth.showTryAnotherWayLink()>
                        <form id="kc-select-try-another-way-form" action="${url.loginAction}" method="post">
                            <div class="${properties.kcFormGroupClass!}">
                                <input type="hidden" name="tryAnotherWay" value="on"/>
                                <a href="#" id="try-another-way"
                                   onclick="document.forms['kc-select-try-another-way-form'].requestSubmit();return false;">${msg("doTryAnotherWay")}</a>
                            </div>
                        </form>
                    </#if>

                    <#nested "socialProviders">

                    <#if displayInfo>
                        <div id="kc-info" class="${properties.kcSignUpClass!}">
                            <div id="kc-info-wrapper" class="${properties.kcInfoAreaWrapperClass!}">
                                <#nested "info">
                            </div>
                        </div>
                    </#if>
                </div>
            </div>

            <@loginFooter.content/>
        </div>
        <p class="es-main__footer">${msg("esFooter")}</p>
    </main>
</div>
</body>
</html>
</#macro>
