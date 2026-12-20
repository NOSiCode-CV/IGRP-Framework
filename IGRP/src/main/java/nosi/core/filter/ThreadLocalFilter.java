package nosi.core.filter;

import java.io.IOException;
import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import nosi.base.ActiveRecord.HibernateUtils;
import nosi.core.webapp.Igrp;
import nosi.core.webapp.security.Permission;

/**
 * @author Marcel Iekiny 
 * 05 Oct 2018
 */
@WebFilter
public class ThreadLocalFilter implements Filter {

	private static final Logger LOG = LogManager.getLogger(ThreadLocalFilter.class);

    public ThreadLocalFilter() {}

	public void destroy() {}

	public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
		 Igrp.set();
	      try {
	    	// pass the request along the filter chain 	    	
	        chain.doFilter(request, response);
	      } finally {
	    	  try {
	    		  closeCurrentSessions();
	    	  } finally {
	    		  try {
	    			  Igrp.remove();
	    		  } finally {
	    			  Permission.clearCache();
	    		  }
	    	  }
	      }
	}

	public void init(FilterConfig fConfig) throws ServletException {}

	/** Never throws, so it cannot hide an exception thrown by the request itself. */
	private static void closeCurrentSessions() {
		try {
			HibernateUtils.closeCurrentSessions();
		} catch (Exception | LinkageError e) { // LinkageError: HibernateUtils could not be initialized
			LOG.error("Could not close the Hibernate sessions of the request", e);
		}
	}

}
