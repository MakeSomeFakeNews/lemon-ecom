package com.lemon.erp.modules.ecom.connector;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Temu 的地区编号（regionId，官方文档 Order Retrieve and Management 的枚举）与 ISO 3166 两位国家代码的对应关系。
 * 订单只给 regionId，收货地址的 regionName1 是英文国家名称，查询物流商也要传 regionId
 */
final class TemuRegions {

    /** 地区编号|两位代码|英文名称 */
    private static final String REGIONS = """
            2|AF|Afghanistan;3|AL|Albania;4|DZ|Algeria;5|AD|Andorra;6|AO|Angola;7|AI|Anguilla;8|AG|Antigua and Barbuda;9|AR|Argentina;
            10|AM|Armenia;11|AW|Aruba;12|AU|Australia;13|AT|Austria;14|AZ|Azerbaijan;15|BS|Bahamas;16|BH|Bahrain;17|BD|Bangladesh;
            18|BB|Barbados;19|BY|Belarus;20|BE|Belgium;21|BZ|Belize;22|BJ|Benin;23|BM|Bermuda;24|BT|Bhutan;25|BO|Bolivia;
            26|BA|Bosnia and Herzegovina;27|BW|Botswana;28|BV|Bouvet Island;29|BR|Brazil;30|IO|British Indian Ocean Territory;
            31|BN|Brunei Darussalam;32|BG|Bulgaria;33|BF|Burkina Faso;34|BI|Burundi;35|KH|Cambodia;36|CM|Cameroon;37|CA|Canada;
            38|CV|Cape Verde;39|KY|Cayman Islands;40|CF|Central African Republic;41|TD|Chad;42|CL|Chile;43|CN|China;
            44|CX|Christmas Island;45|CO|Colombia;46|KM|Comoros;47|CG|Congo;48|CK|Cook Islands;49|CR|Costa Rica;50|HR|Croatia;51|CU|Cuba;
            52|CY|Cyprus;53|CZ|Czech Republic;54|DK|Denmark;55|DJ|Djibouti;56|DM|Dominica;57|DO|Dominican Republic;58|TL|East Timor;
            59|EC|Ecuador;60|EG|Egypt;61|SV|El Salvador;62|GQ|Equatorial Guinea;63|ER|Eritrea;64|EE|Estonia;65|ET|Ethiopia;
            66|FO|Faroe Islands;67|FJ|Fiji;68|FI|Finland;69|FR|France;70|GF|French Guiana;71|PF|French Polynesia;
            72|TF|French Southern Territories;73|GA|Gabon;74|GM|Gambia;75|GE|Georgia;76|DE|Germany;77|GH|Ghana;78|GI|Gibraltar;
            79|GR|Greece;80|GL|Greenland;81|GD|Grenada;82|GP|Guadeloupe;83|GU|Guam;84|GT|Guatemala;85|GN|Guinea;86|GW|Guinea-Bissau;
            87|GY|Guyana;88|HT|Haiti;89|HN|Honduras;90|HU|Hungary;91|IS|Iceland;92|IN|India;93|ID|Indonesia;94|IR|Iran;95|IQ|Iraq;
            96|IE|Ireland;97|IL|Israel;98|IT|Italy;99|JM|Jamaica;100|JP|Japan;101|JO|Jordan;102|KZ|Kazakhstan;103|KE|Kenya;
            104|KI|Kiribati;105|KW|Kuwait;106|KG|Kyrgyzstan;107|LA|Lao People's Democratic Republic;108|LV|Latvia;109|LB|Lebanon;
            110|LS|Lesotho;111|LR|Liberia;112|LI|Liechtenstein;113|LT|Lithuania;114|LU|Luxembourg;115|MO|Macau;116|MK|Macedonia;
            117|MG|Madagascar;118|MW|Malawi;119|MY|Malaysia;120|MV|Maldives;121|ML|Mali;122|MT|Malta;123|MH|Marshall Islands;
            124|MQ|Martinique;125|MR|Mauritania;126|MU|Mauritius;127|YT|Mayotte;128|MX|Mexico;129|FM|Micronesia;130|MD|Moldova;
            131|MC|Monaco;132|MN|Mongolia;133|MS|Montserrat;134|ME|Montenegro;135|MA|Morocco;136|MZ|Mozambique;137|MM|Myanmar;
            138|NA|Namibia;139|NR|Nauru;140|NP|Nepal;141|NL|Netherlands;142|AN|Netherlands Antilles;143|NC|New Caledonia;
            144|NZ|New Zealand;145|NI|Nicaragua;146|NE|Niger;147|NG|Nigeria;148|NU|Niue;149|NF|Norfolk Island;150|KP|North Korea;
            151|NO|Norway;152|OM|Oman;153|PK|Pakistan;154|PW|Palau;155|PS|Palestine;156|PA|Panama;157|PG|Papua New Guinea;
            158|PY|Paraguay;159|PE|Peru;160|PH|Philippines;161|PN|Pitcairn;162|PL|Poland;163|PT|Portugal;164|PR|Puerto Rico;165|QA|Qatar;
            166|RE|Reunion;167|RO|Romania;168|RU|Russian Federation;169|RW|Rwanda;170|LC|Saint Lucia;171|WS|Samoa;172|SM|San Marino;
            173|ST|Sao Tome and Principe;174|SA|Saudi Arabia;175|RS|Serbia;176|SN|Senegal;177|SC|Seychelles;178|SL|Sierra Leone;
            179|SG|Singapore;180|SK|Slovakia (Slovak Republic);181|SI|Slovenia;182|SB|Solomon Islands;183|SO|Somalia;184|ZA|South Africa;
            185|KR|Republic of Korea;186|ES|Spain;187|LK|Sri Lanka;188|SD|Sudan;189|SR|Suriname;190|SZ|Swaziland;191|SE|Sweden;
            192|CH|Switzerland;193|SY|Syrian Arab Republic;194|TW|Taiwan, China;195|TJ|Tajikistan;196|TZ|Tanzania;197|TH|Thailand;
            198|TG|Togo;199|TK|Tokelau;200|TO|Tonga;201|TT|Trinidad and Tobago;202|TN|Tunisia;203|TR|Turkey;204|TM|Turkmenistan;
            205|TC|Turks and Caicos Islands;206|TV|Tuvalu;207|UG|Uganda;208|UA|Ukraine;209|AE|United Arab Emirates;210|GB|United Kingdom;
            211|US|United States;212|UY|Uruguay;213|UZ|Uzbekistan;214|VU|Vanuatu;215|VA|Vatican City State (Holy See);216|VE|Venezuela;
            217|VN|Vietnam;218|VG|Virgin Islands (British);219|VI|Virgin Islands (U.S.);220|WF|Wallis And Futuna Islands;
            221|EH|Western Sahara;222|YE|Yemen;223|YU|Yugoslavia;224|ZM|Zambia;225|ZW|Zimbabwe;226|HK|Hong Kong;235|XK|Kosovo;
            """;
    private static final Map<Long, String> BY_ID = new HashMap<>();
    private static final Map<String, String> BY_NAME = new HashMap<>();
    private static final Map<String, Long> BY_COUNTRY = new HashMap<>();

    static {
        for (String row : REGIONS.replace("\n", "").split(";")) {
            String[] r = row.trim().split("\\|");
            BY_ID.put(Long.valueOf(r[0]), r[1]);
            BY_NAME.put(r[2].toLowerCase(Locale.ROOT), r[1]);
            BY_COUNTRY.put(r[1], Long.valueOf(r[0]));
        }
    }

    private TemuRegions() {
    }

    /** 国家代码：优先按地区编号，其次按名称（已经是两位代码时原样返回），都不认识时返回原名称 */
    static String country(long regionId, String name) {
        String code = BY_ID.get(regionId);
        if (code != null || name == null || name.isBlank()) {
            return code;
        }
        String n = name.trim();
        return n.length() == 2 ? n.toUpperCase(Locale.ROOT) : BY_NAME.getOrDefault(n.toLowerCase(Locale.ROOT), n);
    }

    /** 两位国家代码 → 地区编号，不认识时为 null */
    static Long regionId(String country) {
        return country == null ? null : BY_COUNTRY.get(country.trim().toUpperCase(Locale.ROOT));
    }
}
