package org.crebs.coreui.menu.kokonut;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TitleSearchTest {
    private static List<String> find(String query) {
        return TitleSearch.filter(List.of("[늙은 농부]", "[농부]", "[코코넛 수집가]", "[별을 줍는 사람]"), query, title -> new TitleSearch.Target(title, ""));
    }

    @Test
    void theBracketsRoundATitleDoNotCount() {
        assertEquals(List.of("[농부]", "[늙은 농부]"), find("농부"), "a title that begins with the words comes first");
        assertEquals(List.of("[농부]", "[늙은 농부]"), find("[농부]"));
        assertEquals(List.of("[코코넛 수집가]"), find("ㅋㅋㄴ"));
        assertEquals(4, find("[").size());
        assertEquals(List.of(), find("광부"));
    }
}
