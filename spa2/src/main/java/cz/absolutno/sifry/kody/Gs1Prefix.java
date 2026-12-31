package cz.absolutno.sifry.kody;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What the first three digits of an EAN say: where the producer registered the number (not where the goods were made), or a
 * special meaning.
 */
final class Gs1Prefix {

    enum Kind {
        COUNTRIES, STORE, BOOK, MUSIC, MAGAZINE, COUPON
    }

    final Kind kind;
    /** The codes of the countries (ISO 3166). */
    final String[] countries;

    private Gs1Prefix(Kind kind, String... countries) {
        this.kind = kind;
        this.countries = countries;
    }

    /** By the list of the prefixes of GS1; null for one that is not in it. */
    static Gs1Prefix of(int prefix) {
        if (prefix >= 20 && prefix <= 29 || prefix >= 40 && prefix <= 49 || prefix >= 200 && prefix <= 299)
            return new Gs1Prefix(Kind.STORE);
        if (prefix == 977)
            return new Gs1Prefix(Kind.MAGAZINE);
        if (prefix == 978 || prefix == 979)
            return new Gs1Prefix(Kind.BOOK);
        if (prefix >= 980 && prefix <= 983 || prefix >= 990 && prefix <= 999)
            return new Gs1Prefix(Kind.COUPON);
        for (String row : TABLE) {
            String[] parts = row.split(" ", 3);
            if (prefix >= Integer.parseInt(parts[0]) && prefix <= Integer.parseInt(parts[1]))
                return new Gs1Prefix(Kind.COUNTRIES, parts[2].split(" "));
        }
        return null;
    }

    /** The prefix of an EAN; sheet music has a longer one, 9790. */
    static Gs1Prefix ofEan(String digits) {
        if (digits.startsWith("9790"))
            return new Gs1Prefix(Kind.MUSIC);
        return digits.length() < 3 ? null : of(Integer.parseInt(digits.substring(0, 3)));
    }

    /** The names of the countries; the system knows them. */
    String countryNames(Locale locale) {
        List<String> names = new ArrayList<>();
        for (String country : countries)
            names.add(new Locale("", country).getDisplayCountry(locale));
        StringBuilder sb = new StringBuilder();
        for (String name : names)
            sb.append(sb.length() == 0 ? "" : ", ").append(name);
        return sb.toString();
    }

    /** {from, to, countries} */
    private static final String[] TABLE = {
            "0 19 US", "30 39 US", "50 139 US", "300 379 FR MC", "380 380 BG", "381 381 XK", "383 383 SI", "385 385 HR",
            "387 387 BA", "389 389 ME", "400 440 DE", "450 459 JP", "460 469 RU", "470 470 KG", "471 471 TW", "474 474 EE",
            "475 475 LV", "476 476 AZ", "477 477 LT", "478 478 UZ", "479 479 LK", "480 480 PH", "481 481 BY", "482 482 UA",
            "483 483 TM", "484 484 MD", "485 485 AM", "486 486 GE", "487 487 KZ", "488 488 TJ", "489 489 HK", "490 499 JP",
            "500 509 GB", "520 521 GR", "528 528 LB", "529 529 CY", "530 530 AL", "531 531 MK", "535 535 MT", "539 539 IE",
            "540 549 BE LU", "560 560 PT", "569 569 IS", "570 579 DK FO GL", "590 590 PL", "594 594 RO", "599 599 HU",
            "600 601 ZA", "603 603 GH", "604 604 SN", "605 605 UG", "606 606 AO", "607 607 OM", "608 608 BH", "609 609 MU",
            "611 611 MA", "612 612 SO", "613 613 DZ", "615 615 NG", "616 616 KE", "617 617 CM", "618 618 CI", "619 619 TN",
            "620 620 TZ", "621 621 SY", "622 622 EG", "624 624 LY", "625 625 JO", "626 626 IR", "627 627 KW", "628 628 SA",
            "629 629 AE", "630 630 QA", "631 631 NA", "632 632 RW", "640 649 FI", "680 681 CN", "690 699 CN", "700 709 NO",
            "729 729 IL", "730 739 SE", "740 740 GT", "741 741 SV", "742 742 HN", "743 743 NI", "744 744 CR", "745 745 PA",
            "746 746 DO", "750 750 MX", "754 755 CA", "759 759 VE", "760 769 CH LI", "770 771 CO", "773 773 UY", "775 775 PE",
            "777 777 BO", "778 779 AR", "780 780 CL", "784 784 PY", "786 786 EC", "789 790 BR", "800 839 IT SM VA",
            "840 849 ES AD", "850 850 CU", "858 858 SK", "859 859 CZ", "860 860 RS", "865 865 MN", "867 867 KP", "868 869 TR",
            "870 879 NL", "880 881 KR", "883 883 MM", "884 884 KH", "885 885 TH", "887 887 LA", "888 888 SG", "890 890 IN",
            "893 893 VN", "894 894 BD", "896 896 PK", "899 899 ID", "900 919 AT", "930 939 AU", "940 949 NZ", "955 955 MY",
            "958 958 MO",
    };
}
