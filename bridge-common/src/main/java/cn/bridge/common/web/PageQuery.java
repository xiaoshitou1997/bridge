package cn.bridge.common.web;

public interface PageQuery {
    int DEFAULT_PAGE = 1;
    int DEFAULT_SIZE = 20;
    int MAX_SIZE = 100;

    Integer getPage();

    Integer getSize();

    String getSort();
}
